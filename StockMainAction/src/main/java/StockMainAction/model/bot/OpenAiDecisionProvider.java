package StockMainAction.model.bot;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** Non-blocking OpenAI Responses API adapter. It only returns an intent; local risk checks still execute it. */
public final class OpenAiDecisionProvider implements AiDecisionProvider {
    private static final URI RESPONSES_URI = URI.create("https://api.openai.com/v1/responses");
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient client;
    private final String apiKey;
    private final String model;

    public OpenAiDecisionProvider(String apiKey, String model) {
        if (apiKey == null || apiKey.isBlank()) throw new IllegalArgumentException("API key is required");
        this.apiKey = apiKey.strip();
        this.model = model == null || model.isBlank() ? "gpt-5-mini" : model.strip();
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    }

    public static OpenAiDecisionProvider fromEnvironment(Path workingDirectory) throws IOException {
        String key = System.getenv("OPENAI_API_KEY");
        String model = System.getenv("OPENAI_MODEL");
        Path envFile = locateEnvFile(workingDirectory);
        if (key == null || key.isBlank()) {
            if (Files.isRegularFile(envFile)) key = readEnvValue(envFile, "OPENAI_API_KEY");
        }
        if ((model == null || model.isBlank()) && Files.isRegularFile(envFile)) {
            model = readEnvValue(envFile, "OPENAI_MODEL");
        }
        return new OpenAiDecisionProvider(key, model);
    }

    private static Path locateEnvFile(Path workingDirectory) {
        Path direct = workingDirectory.resolve(".env.local").normalize();
        if (Files.isRegularFile(direct)) return direct;
        return workingDirectory.resolve("StockMainAction").resolve(".env.local").normalize();
    }

    @Override
    public CompletableFuture<BotDecision> request(String botId, MarketSnapshot snapshot) {
        try {
            String body = buildRequest(botId, snapshot);
            HttpRequest request = HttpRequest.newBuilder(RESPONSES_URI)
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            return client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .thenApply(response -> {
                        if (response.statusCode() < 200 || response.statusCode() >= 300) {
                            throw new IllegalStateException("OpenAI HTTP " + response.statusCode());
                        }
                        return parseDecision(response.body());
                    });
        } catch (Exception ex) {
            return CompletableFuture.failedFuture(ex);
        }
    }

    private String buildRequest(String botId, MarketSnapshot s) throws IOException {
        ObjectNode root = json.createObjectNode();
        root.put("model", model);
        root.put("store", false);
        root.put("max_output_tokens", 400);
        root.putObject("reasoning").put("effort", "low");
        root.put("instructions", "You are an elite trading-game opponent. Use only the supplied public market data. "
                + "Return a conservative decision. Never exceed 25% of available resources.");
        root.put("input", String.format(Locale.ROOT,
                "bot=%s tick=%d price=%.4f sma=%.4f rsi=%.3f volatility=%.5f trend=%.5f "
                        + "bestBid=%.4f bestAsk=%.4f bidVolume=%d askVolume=%d cash=%.2f stocks=%d "
                        + "equity=%.2f positionRatio=%.4f averageCost=%.4f unrealizedReturn=%.4f "
                        + "openOrders=%d macdHist=%.5f stochasticK=%.3f vwap=%.4f averageVolume=%.2f lastVolume=%d",
                botId, s.tick(), s.price(), s.sma(), s.rsi(), s.volatility(), s.trend(),
                s.bestBid(), s.bestAsk(), s.bidVolume(), s.askVolume(),
                s.availableFunds(), s.availableStocks(), s.equity(), s.positionRatio(),
                s.averageCost(), s.unrealizedReturn(), s.openOrderCount(), s.macdHistogram(),
                s.stochasticK(), s.vwap(), s.averageVolume(), s.lastTradeVolume()));

        ObjectNode format = root.putObject("text").putObject("format");
        format.put("type", "json_schema");
        format.put("name", "bot_decision");
        format.put("strict", true);
        ObjectNode schema = format.putObject("schema");
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        enumProperty(properties, "action", "BUY", "SELL", "HOLD");
        enumProperty(properties, "orderType", "LIMIT", "MARKET", "FOK");
        numberProperty(properties, "quantityRatio", 0.0, 0.25);
        ObjectNode offset = properties.putObject("priceOffsetTicks");
        offset.put("type", "integer"); offset.put("minimum", -5); offset.put("maximum", 5);
        numberProperty(properties, "confidence", 0.0, 1.0);
        ObjectNode reason = properties.putObject("reason");
        reason.put("type", "string"); reason.put("maxLength", 240);
        ArrayNode required = schema.putArray("required");
        for (String name : new String[]{"action", "orderType", "quantityRatio", "priceOffsetTicks", "confidence", "reason"}) {
            required.add(name);
        }
        schema.put("additionalProperties", false);
        return json.writeValueAsString(root);
    }

    BotDecision parseDecision(String responseBody) {
        try {
            JsonNode root = json.readTree(responseBody);
            for (JsonNode item : root.path("output")) {
                for (JsonNode content : item.path("content")) {
                    if ("output_text".equals(content.path("type").asText())) {
                        JsonNode d = json.readTree(content.path("text").asText());
                        return new BotDecision(
                                BotDecision.Action.valueOf(d.path("action").asText("HOLD")),
                                StockMainAction.model.core.OrderType.valueOf(d.path("orderType").asText("LIMIT")),
                                d.path("quantityRatio").asDouble(0.0),
                                d.path("priceOffsetTicks").asInt(0),
                                d.path("confidence").asDouble(0.0),
                                d.path("reason").asText(""));
                    }
                }
            }
            throw new IllegalStateException("OpenAI response contained no structured decision");
        } catch (RuntimeException | IOException ex) {
            throw new IllegalStateException("Invalid OpenAI decision response", ex);
        }
    }

    private static void enumProperty(ObjectNode properties, String name, String... values) {
        ObjectNode node = properties.putObject(name); node.put("type", "string");
        ArrayNode choices = node.putArray("enum"); for (String value : values) choices.add(value);
    }

    private static void numberProperty(ObjectNode properties, String name, double min, double max) {
        ObjectNode node = properties.putObject(name); node.put("type", "number");
        node.put("minimum", min); node.put("maximum", max);
    }

    private static String readEnvValue(Path file, String name) throws IOException {
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String trimmed = line.strip();
            if (trimmed.startsWith(name + "=")) {
                String value = trimmed.substring(name.length() + 1).strip();
                if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                    value = value.substring(1, value.length() - 1);
                }
                return value;
            }
        }
        return null;
    }

    @Override public void close() { }
}
