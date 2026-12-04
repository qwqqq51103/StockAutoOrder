package StockMainAction.persistence.codec;

import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import StockMainAction.persistence.validation.GameSessionSnapshotValidator;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.BeliefSubjectKind;
import StockMainAction.model.belief.BeliefView;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import java.io.IOException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;

/**
 * Versioned UTF-8 JSON codec for {@link GameSessionSnapshot}.
 *
 * <p>The payload is canonicalized independently and the SHA-256 digest covers
 * only those payload bytes.  Envelope metadata is deliberately not gameplay
 * authority.  Unknown fields are ignored for forward-compatible diagnostics,
 * while all required V1 fields and all supported versions are fail-closed.</p>
 */
public final class GameSessionSaveCodec {
    public static final String FORMAT_MAGIC = "STOCK_GAME_SAVE";
    public static final int ENVELOPE_VERSION = 1;
    public static final int SNAPSHOT_SCHEMA_VERSION = GameSessionSnapshot.SCHEMA_VERSION;
    public static final String BUILD_VERSION = "UNKNOWN";
    public static final String UNKNOWN_FIELD_POLICY = "IGNORE_UNKNOWN";
    public static final String INTEGRITY_ALGORITHM = "SHA-256";
    public static final long DEFAULT_MAX_SAVE_BYTES = 64L * 1024L * 1024L;
    public static final int MAX_DISPLAY_NAME_LENGTH = 80;

    private static final Set<String> ENVELOPE_REQUIRED = Set.of(
            "formatMagic", "envelopeVersion", "snapshotSchemaVersion", "gameBuildVersion",
            "saveId", "createdAt", "savedAt", "logicalTick", "payloadBytes", "payload",
            "integrity");
    private static final Set<String> INTEGRITY_REQUIRED = Set.of("algorithm", "digest");
    private static final Set<String> SNAPSHOT_REQUIRED = Set.of(
            "schemaVersion", "metadata", "session", "world", "marketAnalyzer", "candle",
            "orderBook", "accounts", "transactionJournal", "rng", "events", "identities",
            "actorRuntimes", "goalBeliefRisk", "pendingObservations");

    private static final Map<Class<?>, String> SCHEMA2_STRIP_NONBLANK = Map.ofEntries(
            Map.entry(GameSessionSnapshot.LaoWangDepthV2Continuation.class, "actorId symbol"),
            Map.entry(GameSessionSnapshot.SnapshotMetadata.class, "snapshotId sessionId boundary"),
            Map.entry(GameSessionSnapshot.SessionSnapshot.class, "sessionId activeMode rulesetReference"),
            Map.entry(GameSessionSnapshot.WorldSnapshot.class, "symbol"),
            Map.entry(GameSessionSnapshot.CandleSnapshot.class, "pattern"),
            Map.entry(GameSessionSnapshot.OrderBookSnapshot.class, "matchingMode"),
            Map.entry(GameSessionSnapshot.WorkingOrderSnapshot.class, "orderId ownerId accountId symbol side orderType status reservationKind"),
            Map.entry(GameSessionSnapshot.AccountSnapshot.class, "accountId ownerId"),
            Map.entry(GameSessionSnapshot.AccountAuditEntry.class, "operation"),
            Map.entry(GameSessionSnapshot.TransactionRecordSnapshot.class, "transactionId"),
            Map.entry(GameSessionSnapshot.RngStreamSnapshot.class, "streamId algorithmId"),
            Map.entry(GameSessionSnapshot.EventFrameSnapshot.class, "eventId title"),
            Map.entry(GameSessionSnapshot.EventDefinitionSnapshot.class, "eventId title"),
            Map.entry(GameSessionSnapshot.IdentitySnapshot.class, "actorId accountId family legacyTraderId legacyTraderType"),
            Map.entry(GameSessionSnapshot.ActorRuntimeSnapshot.class, "actorId family accountId activeMode"),
            Map.entry(GameSessionSnapshot.GoalBeliefRiskSnapshot.class, "actorId activeMode"),
            Map.entry(GameSessionSnapshot.PendingGoalSnapshot.class, "actorId actualGoalId decisionGoalId symbol goalType"),
            Map.entry(GameSessionSnapshot.GoalSnapshot.class, "goalId actorId symbol goalType state"),
            Map.entry(GameSessionSnapshot.GoalEvidenceSnapshot.class, "lifecycle lastDecisionOperation lastDecisionReason"),
            Map.entry(GameSessionSnapshot.BeliefRuntimeSnapshot.class, "activeMode requestedMode"),
            Map.entry(GameSessionSnapshot.BeliefStateSnapshot.class, "key subject proposition category stance lifecycle"),
            Map.entry(GameSessionSnapshot.PendingObservationSnapshot.class, "actorId sourceIdentity kind side orderType"),
            Map.entry(GameSessionSnapshot.RiskSnapshot.class, "state cause reasonCode"),
            Map.entry(StockMainAction.model.agent.NamedAgentRuntime.ContinuationState.class, "actorId symbol"),
            Map.entry(StockMainAction.model.agent.LaoWangGoalAwareRuntime.ContinuationState.class, "actorId symbol"),
            Map.entry(StockMainAction.model.agent.LaoWangGoalDecisionCoordinator.ContinuationState.class, "actorId symbol"),
            Map.entry(StockMainAction.model.agent.LaoWangActualGoalMutationAdapter.PendingCreate.class, "actualGoalId decisionGoalId symbol"),
            Map.entry(StockMainAction.model.agent.ShadowGoal.class, "goalId ownerAgentId symbol"),
            Map.entry(StockMainAction.model.agent.GoalThesis.class, "thesisId actorId"),
            Map.entry(StockMainAction.model.belief.ActorBeliefEngine.ContinuationState.class, "actorId"),
            Map.entry(StockMainAction.model.belief.BeliefProposition.class, "namespace propositionId category"),
            Map.entry(StockMainAction.model.belief.Evidence.class, "provenanceKey"),
            Map.entry(StockMainAction.model.agent.policy.RiskAssessment.class, "reasonCode"),
            Map.entry(StockMainAction.model.agent.RiskRecoveryPolicy.Evaluation.class, "reasonCode"),
            Map.entry(StockMainAction.model.strategy.ExecutionProposal.class, "reasonCode"));

    private static final Map<Class<?>, String> SCHEMA2_TRIM_NONBLANK = Map.ofEntries(
            Map.entry(StockMainAction.model.agent.AgentGoal.class, "goalId ownerAgentId symbol"),
            Map.entry(StockMainAction.model.agent.LaoWangRuntimeSupport.Snapshot.class, "actorAgentId"));

    private static final Map<Class<?>, String> SCHEMA2_STRIP_ALLOW_EMPTY = Map.ofEntries(
            Map.entry(GameSessionSnapshot.AccountAuditEntry.class, "failureReason"),
            Map.entry(GameSessionSnapshot.TransactionRecordSnapshot.class, "failureReason"),
            Map.entry(GameSessionSnapshot.ActorRuntimeSnapshot.class, "phase"),
            Map.entry(GameSessionSnapshot.PendingGoalSnapshot.class, "reasonCategory"),
            Map.entry(GameSessionSnapshot.GoalSnapshot.class, "reasonCategory"),
            Map.entry(GameSessionSnapshot.PendingObservationSnapshot.class, "semantic"),
            Map.entry(StockMainAction.model.agent.AgentGoal.class, "reasonCategory"),
            Map.entry(StockMainAction.model.agent.LaoWangActualGoalMutationAdapter.PendingCreate.class, "reasonCategory"),
            Map.entry(StockMainAction.model.agent.LaoWangActualGoalMutationAdapter.MutationResult.class, "reasonCode"),
            Map.entry(StockMainAction.model.agent.GoalDecision.class, "reasonCode"),
            Map.entry(StockMainAction.model.agent.GoalEvidenceAssessment.class, "reasonCode"),
            Map.entry(StockMainAction.model.agent.GoalEvidenceState.class, "actorId"),
            Map.entry(StockMainAction.model.belief.OwnExecutionObservation.class, "reason"),
            Map.entry(StockMainAction.model.strategy.ExecutionProposal.class, "reason"));

    private static final Map<Class<?>, String> SCHEMA2_STRIP_ALLOW_EMPTY_NON_NULL = Map.ofEntries(
            Map.entry(GameSessionSnapshot.RiskSnapshot.class, "trackedGoalId"),
            Map.entry(StockMainAction.model.agent.RiskRecoveryPolicy.StateSnapshot.class, "trackedGoalId"),
            Map.entry(StockMainAction.model.agent.policy.LaoWangGoalLifecyclePolicy.ContinuationState.class,
                    "currentGoalId"));

    private static final Map<Class<?>, String> SCHEMA2_NULLABLE_STRIP_NONBLANK = Map.ofEntries(
            Map.entry(GameSessionSnapshot.TransactionRecordSnapshot.class, "side orderType transactionType buyerId sellerId buyerAccountId sellerAccountId initiatingTraderType matchingMode"),
            Map.entry(GameSessionSnapshot.EventSnapshot.class, "requestedEventId"),
            Map.entry(GameSessionSnapshot.ActorRuntimeSnapshot.class, "currentGoalId"),
            Map.entry(GameSessionSnapshot.GoalSnapshot.class, "terminationReason"),
            Map.entry(GameSessionSnapshot.GoalEvidenceSnapshot.class, "activeGoalType"));

    private static final Map<Class<?>, String> SCHEMA2_UNCHANGED_NON_NULL = Map.ofEntries(
            Map.entry(GameSessionSnapshot.EventFrameSnapshot.class, "description"),
            Map.entry(GameSessionSnapshot.EventDefinitionSnapshot.class, "description"),
            Map.entry(StockMainAction.model.strategy.OrderIntent.class, "reason"));

    private final ObjectMapper mapper;
    private final long maxSaveBytes;

    public GameSessionSaveCodec() {
        this(DEFAULT_MAX_SAVE_BYTES);
    }

    public GameSessionSaveCodec(long maxSaveBytes) {
        if (maxSaveBytes <= 0) throw new IllegalArgumentException("maxSaveBytes must be positive");
        this.maxSaveBytes = maxSaveBytes;
        this.mapper = new ObjectMapper();
        mapper.configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true);
        mapper.configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
        mapper.configure(JsonGenerator.Feature.QUOTE_NON_NUMERIC_NUMBERS, true);
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        mapper.configure(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES, true);
        mapper.configure(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, true);
        SimpleModule continuationModule = new SimpleModule("schema2-exact-continuation");
        continuationModule.addSerializer(BeliefSubject.class, new BeliefSubjectSerializer());
        continuationModule.addDeserializer(BeliefSubject.class, new BeliefSubjectDeserializer());
        continuationModule.addSerializer(BeliefView.class, new BeliefViewSerializer());
        continuationModule.addDeserializer(BeliefView.class, new BeliefViewDeserializer());
        continuationModule.addSerializer(OptionalLong.class, new OptionalLongSerializer());
        continuationModule.addDeserializer(OptionalLong.class, new OptionalLongDeserializer());
        mapper.registerModule(continuationModule);
    }

    public long maxSaveBytes() {
        return maxSaveBytes;
    }

    public EncodedSave encode(GameSessionSnapshot snapshot, SaveId saveId, Instant savedAt) {
        return encode(snapshot, saveId, savedAt, null);
    }

    /**
     * Encodes a save with optional player-facing metadata.  The display name
     * lives in the envelope, outside the canonical gameplay payload, so it
     * cannot affect restore semantics or the continuation fingerprint.
     */
    public EncodedSave encode(GameSessionSnapshot snapshot, SaveId saveId,
            Instant savedAt, String displayName) {
        return encodeCore(snapshot, saveId, savedAt, displayName);
    }

    private EncodedSave encodeCore(GameSessionSnapshot snapshot, SaveId saveId,
            Instant savedAt, String displayName) {
        Objects.requireNonNull(snapshot, "snapshot");
        SaveId id = requireSaveId(saveId);
        Instant writeTime = Objects.requireNonNull(savedAt, "savedAt");
        String normalizedDisplayName = normalizeDisplayName(displayName);
        validateSnapshot(snapshot);
        if (!isSupportedSnapshotSchema(snapshot.schemaVersion())) {
            throw new SaveCodecException(SaveCodecException.Code.UNSUPPORTED_SNAPSHOT_VERSION,
                    "unsupported snapshot schema version: " + snapshot.schemaVersion());
        }
        try {
            byte[] payload = mapper.writeValueAsBytes(snapshot);
            JsonNode payloadNode = readTree(payload, "snapshot payload");
            byte[] canonicalPayload = mapper.writeValueAsBytes(payloadNode);
            if (!MessageDigest.isEqual(payload, canonicalPayload)) {
                // ObjectMapper's canonical settings should make this impossible;
                // use the tree bytes as the single authoritative payload if a
                // provider ever changes record ordering.
                payload = canonicalPayload;
            }
            ObjectNode envelope = mapper.createObjectNode();
            envelope.put("formatMagic", FORMAT_MAGIC);
            envelope.put("envelopeVersion", ENVELOPE_VERSION);
            envelope.put("snapshotSchemaVersion", snapshot.schemaVersion());
            envelope.put("gameBuildVersion", BUILD_VERSION);
            envelope.put("saveId", id.value());
            if (normalizedDisplayName != null) {
                envelope.put("displayName", normalizedDisplayName);
            }
            envelope.put("createdAt", Instant.ofEpochMilli(
                    snapshot.metadata().capturedAtEpochMillis()).toString());
            envelope.put("savedAt", writeTime.toString());
            envelope.put("logicalTick", snapshot.session().tick());
            envelope.put("payloadBytes", payload.length);
            envelope.set("payload", readTree(payload, "snapshot payload"));
            ObjectNode integrity = mapper.createObjectNode();
            integrity.put("algorithm", INTEGRITY_ALGORITHM);
            integrity.put("digest", digestHex(payload));
            envelope.set("integrity", integrity);
            byte[] bytes = mapper.writeValueAsBytes(envelope);
            ensureWithinLimit(bytes.length, "encoded save");
            return new EncodedSave(id, bytes, payload.length, snapshot.session().tick(), writeTime);
        } catch (SaveCodecException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_SNAPSHOT,
                    "snapshot could not be encoded", exception);
        }
    }

    public EncodedSave encode(GameSessionSnapshot snapshot, String saveId, Instant savedAt) {
        return encode(snapshot, SaveId.of(saveId), savedAt);
    }

    public EncodedSave encode(GameSessionSnapshot snapshot, String saveId,
            Instant savedAt, String displayName) {
        return encode(snapshot, SaveId.of(saveId), savedAt, displayName);
    }

    public DecodedSave decode(byte[] persistedBytes) {
        return decodeCore(persistedBytes);
    }

    private DecodedSave decodeCore(byte[] persistedBytes) {
        if (persistedBytes == null) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FORMAT,
                    "save bytes are required");
        }
        ensureWithinLimit(persistedBytes.length, "persisted save");
        String json = strictUtf8(persistedBytes);
        JsonNode root = readTree(json, "save envelope");
        requireObject(root, "save envelope");
        requireFields(root, ENVELOPE_REQUIRED, "save envelope");
        String magic = requiredText(root, "formatMagic");
        if (!FORMAT_MAGIC.equals(magic)) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_MAGIC,
                    "unexpected save format magic");
        }
        int envelopeVersion = requiredInt(root, "envelopeVersion");
        if (envelopeVersion != ENVELOPE_VERSION) {
            throw new SaveCodecException(SaveCodecException.Code.UNSUPPORTED_ENVELOPE_VERSION,
                    "unsupported envelope version: " + envelopeVersion);
        }
        int schemaVersion = requiredInt(root, "snapshotSchemaVersion");
        if (!isSupportedSnapshotSchema(schemaVersion)) {
            throw new SaveCodecException(SaveCodecException.Code.UNSUPPORTED_SNAPSHOT_VERSION,
                    "unsupported snapshot schema version: " + schemaVersion);
        }
        String buildVersion = requiredText(root, "gameBuildVersion");
        SaveId saveId = parseSaveId(requiredText(root, "saveId"));
        Instant createdAt = parseInstant(root, "createdAt");
        Instant savedAt = parseInstant(root, "savedAt");
        long logicalTick = requiredLong(root, "logicalTick");
        if (logicalTick < 0) invalidNumber("logicalTick");
        long declaredPayloadBytes = requiredLong(root, "payloadBytes");
        if (declaredPayloadBytes < 0 || declaredPayloadBytes > maxSaveBytes) {
            throw new SaveCodecException(SaveCodecException.Code.SAVE_TOO_LARGE,
                    "declared payload exceeds codec limit");
        }
        JsonNode payloadNode = root.get("payload");
        requireObject(payloadNode, "payload");
        int payloadSchemaVersion = requiredInt(payloadNode, "schemaVersion");
        if (payloadSchemaVersion != schemaVersion) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD,
                    "envelope and payload snapshot schema versions differ");
        }
        requireFields(payloadNode, snapshotRequiredFields(schemaVersion), "snapshot payload");
        byte[] payload = writeCanonical(payloadNode, "snapshot payload");
        if (declaredPayloadBytes != payload.length) {
            throw new SaveCodecException(SaveCodecException.Code.INTEGRITY_CHECK_FAILED,
                    "declared payload size does not match canonical payload");
        }
        JsonNode integrity = root.get("integrity");
        requireObject(integrity, "integrity");
        requireFields(integrity, INTEGRITY_REQUIRED, "integrity");
        String algorithm = requiredText(integrity, "algorithm");
        if (!INTEGRITY_ALGORITHM.equals(algorithm)) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD,
                    "unsupported integrity algorithm: " + algorithm);
        }
        String expectedDigest = requiredText(integrity, "digest");
        String actualDigest = digestHex(payload);
        if (!MessageDigest.isEqual(expectedDigest.toLowerCase(Locale.ROOT)
                .getBytes(StandardCharsets.US_ASCII),
                actualDigest.getBytes(StandardCharsets.US_ASCII))) {
            throw new SaveCodecException(SaveCodecException.Code.INTEGRITY_CHECK_FAILED,
                    "save payload digest mismatch");
        }
        if (schemaVersion == GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2) {
            validateSchema2Wire(payloadNode, GameSessionSnapshot.class, "payload");
        }
        GameSessionSnapshot snapshot = decodeSnapshot(payloadNode);
        if (snapshot.session().tick() != logicalTick) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD,
                    "envelope logicalTick differs from snapshot session tick");
        }
        return new DecodedSave(saveId, buildVersion, envelopeVersion, schemaVersion,
                createdAt, savedAt, logicalTick, payload.length, snapshot);
    }

    /**
     * Inspects only the bounded save envelope and selected payload metadata.
     * It never deserializes a {@link GameSessionSnapshot}, restores a model, or
     * publishes a session.  This is the read-only path used by Save Manager
     * inventory screens.
     */
    public SaveMetadata inspect(byte[] persistedBytes) {
        if (persistedBytes == null) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FORMAT,
                    "save bytes are required");
        }
        ensureWithinLimit(persistedBytes.length, "persisted save");
        String json = strictUtf8(persistedBytes);
        JsonNode root = readTree(json, "save envelope");
        requireObject(root, "save envelope");
        requireFields(root, ENVELOPE_REQUIRED, "save envelope");

        String magic = requiredText(root, "formatMagic");
        if (!FORMAT_MAGIC.equals(magic)) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_MAGIC,
                    "unexpected save format magic");
        }
        int envelopeVersion = requiredInt(root, "envelopeVersion");
        if (envelopeVersion != ENVELOPE_VERSION) {
            throw new SaveCodecException(SaveCodecException.Code.UNSUPPORTED_ENVELOPE_VERSION,
                    "unsupported envelope version: " + envelopeVersion);
        }
        int schemaVersion = requiredInt(root, "snapshotSchemaVersion");
        if (!isSupportedSnapshotSchema(schemaVersion)) {
            throw new SaveCodecException(SaveCodecException.Code.UNSUPPORTED_SNAPSHOT_VERSION,
                    "unsupported snapshot schema version: " + schemaVersion);
        }
        String buildVersion = requiredText(root, "gameBuildVersion");
        SaveId saveId = parseSaveId(requiredText(root, "saveId"));
        Instant createdAt = parseInstant(root, "createdAt");
        Instant savedAt = parseInstant(root, "savedAt");
        long logicalTick = requiredLong(root, "logicalTick");
        if (logicalTick < 0) invalidNumber("logicalTick");
        long declaredPayloadBytes = requiredLong(root, "payloadBytes");
        if (declaredPayloadBytes < 0 || declaredPayloadBytes > maxSaveBytes) {
            throw new SaveCodecException(SaveCodecException.Code.SAVE_TOO_LARGE,
                    "declared payload exceeds codec limit");
        }

        JsonNode payloadNode = root.get("payload");
        requireObject(payloadNode, "payload");
        requireFields(payloadNode, snapshotRequiredFields(schemaVersion), "snapshot payload");
        int payloadSchemaVersion = requiredInt(payloadNode, "schemaVersion");
        if (payloadSchemaVersion != schemaVersion) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD,
                    "envelope and payload snapshot schema versions differ");
        }
        byte[] payload = writeCanonical(payloadNode, "snapshot payload");
        if (declaredPayloadBytes != payload.length) {
            throw new SaveCodecException(SaveCodecException.Code.INTEGRITY_CHECK_FAILED,
                    "declared payload size does not match canonical payload");
        }
        JsonNode integrity = root.get("integrity");
        requireObject(integrity, "integrity");
        requireFields(integrity, INTEGRITY_REQUIRED, "integrity");
        String algorithm = requiredText(integrity, "algorithm");
        if (!INTEGRITY_ALGORITHM.equals(algorithm)) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD,
                    "unsupported integrity algorithm: " + algorithm);
        }
        String expectedDigest = requiredText(integrity, "digest");
        String actualDigest = digestHex(payload);
        if (!MessageDigest.isEqual(expectedDigest.toLowerCase(Locale.ROOT)
                .getBytes(StandardCharsets.US_ASCII), actualDigest.getBytes(StandardCharsets.US_ASCII))) {
            throw new SaveCodecException(SaveCodecException.Code.INTEGRITY_CHECK_FAILED,
                    "save payload digest mismatch");
        }

        JsonNode session = requiredObjectField(payloadNode, "session");
        long snapshotTick = requiredLong(session, "tick");
        if (snapshotTick != logicalTick) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD,
                    "envelope logicalTick differs from snapshot session tick");
        }
        String activeMode = requiredText(session, "activeMode");
        JsonNode world = requiredObjectField(payloadNode, "world");
        String symbol = requiredText(world, "symbol");
        double currentPrice = requiredDouble(world, "currentPrice");
        double playerTotalAssets = inspectPlayerTotalAssets(payloadNode, currentPrice);
        String displayName = normalizeDisplayName(optionalText(root, "displayName"));
        return new SaveMetadata(saveId, displayName, buildVersion, createdAt, savedAt,
                logicalTick, symbol, activeMode, playerTotalAssets, schemaVersion);
    }

    ObjectMapper mapperForTests() {
        return mapper.copy();
    }

    private GameSessionSnapshot decodeSnapshot(JsonNode payloadNode) {
        try {
            GameSessionSnapshot snapshot = mapper.treeToValue(payloadNode, GameSessionSnapshot.class);
            validateSnapshot(snapshot);
            return snapshot;
        } catch (SaveCodecException exception) {
            throw exception;
        } catch (RuntimeException | IOException exception) {
            SaveCodecException.Code code = looksLikeEnumFailure(exception)
                    ? SaveCodecException.Code.INVALID_ENUM : SaveCodecException.Code.INVALID_SNAPSHOT;
            throw new SaveCodecException(code, "snapshot payload is invalid", exception);
        }
    }

    private void validateSnapshot(GameSessionSnapshot snapshot) {
        try {
            GameSessionSnapshotValidator.validate(snapshot);
        } catch (RuntimeException exception) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_SNAPSHOT,
                    "snapshot validation failed", exception);
        }
    }

    private static Set<String> snapshotRequiredFields(int schemaVersion) {
        if (schemaVersion == GameSessionSnapshot.SCHEMA_VERSION) return SNAPSHOT_REQUIRED;
        if (schemaVersion == GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2) {
            java.util.HashSet<String> required = new java.util.HashSet<>(SNAPSHOT_REQUIRED);
            required.add("laoWangDepthV2Continuation");
            return Set.copyOf(required);
        }
        throw new SaveCodecException(SaveCodecException.Code.UNSUPPORTED_SNAPSHOT_VERSION,
                "unsupported snapshot schema version: " + schemaVersion);
    }

    private static boolean isSupportedSnapshotSchema(int schemaVersion) {
        return schemaVersion == GameSessionSnapshot.SCHEMA_VERSION
                || schemaVersion == GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2;
    }

    private static boolean looksLikeEnumFailure(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof IllegalArgumentException
                    && current.getMessage() != null
                    && current.getMessage().toLowerCase().contains("enum")) return true;
            current = current.getCause();
        }
        return false;
    }

    private JsonNode readTree(byte[] bytes, String field) {
        try {
            return mapper.readTree(bytes);
        } catch (IOException | RuntimeException exception) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FORMAT,
                    field + " is not valid JSON", exception);
        }
    }

    private JsonNode readTree(String json, String field) {
        try (JsonParser parser = mapper.getFactory().createParser(json)) {
            JsonNode node = mapper.readTree(parser);
            if (parser.nextToken() != null) {
                throw new IOException("trailing JSON token");
            }
            return node;
        } catch (IOException | RuntimeException exception) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FORMAT,
                    field + " is not valid JSON", exception);
        }
    }

    private byte[] writeCanonical(JsonNode node, String field) {
        try {
            return mapper.writeValueAsBytes(node);
        } catch (IOException exception) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FORMAT,
                    field + " could not be canonicalized", exception);
        }
    }

    private static String strictUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException exception) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FORMAT,
                    "save is not valid UTF-8", exception);
        }
    }

    private static void requireObject(JsonNode node, String field) {
        if (node == null || !node.isObject()) {
            throw new SaveCodecException(SaveCodecException.Code.MISSING_REQUIRED_FIELD,
                    field + " must be an object");
        }
    }

    private static void requireFields(JsonNode object, Set<String> required, String field) {
        List<String> missing = new ArrayList<>();
        for (String name : required) if (!object.has(name) || object.get(name).isNull()) missing.add(name);
        if (!missing.isEmpty()) {
            throw new SaveCodecException(SaveCodecException.Code.MISSING_REQUIRED_FIELD,
                    field + " missing required fields: " + missing);
        }
    }

    private static String requiredText(JsonNode object, String field) {
        JsonNode node = object.get(field);
        if (node == null || !node.isTextual() || node.textValue().isBlank()) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD,
                    field + " must be a non-blank string");
        }
        return node.textValue();
    }

    private static String optionalText(JsonNode object, String field) {
        JsonNode node = object.get(field);
        if (node == null || node.isNull()) return "";
        if (!node.isTextual()) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD,
                    field + " must be a string");
        }
        return node.textValue().strip();
    }

    private static JsonNode requiredObjectField(JsonNode object, String field) {
        JsonNode node = object.get(field);
        requireObject(node, field);
        return node;
    }

    private static double requiredDouble(JsonNode object, String field) {
        JsonNode node = object.get(field);
        if (node == null || !node.isNumber() || !Double.isFinite(node.doubleValue())
                || node.doubleValue() <= 0) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_NUMBER,
                    field + " must be a finite number");
        }
        return node.doubleValue();
    }

    private static double inspectPlayerTotalAssets(JsonNode payload, double currentPrice) {
        JsonNode accounts = payload.get("accounts");
        if (accounts == null || !accounts.isArray()) {
            throw new SaveCodecException(SaveCodecException.Code.MISSING_REQUIRED_FIELD,
                    "accounts must be an array");
        }
        for (JsonNode account : accounts) {
            requireObject(account, "account");
            if (!"actor.personal".equals(optionalText(account, "ownerId"))) continue;
            long availableCash = requiredLong(account, "availableCashCents");
            long frozenCash = requiredLong(account, "frozenCashCents");
            int availableShares = requiredInt(account, "availableShares");
            int frozenShares = requiredInt(account, "frozenShares");
            if (availableCash < 0 || frozenCash < 0 || availableShares < 0 || frozenShares < 0) {
                throw new SaveCodecException(SaveCodecException.Code.INVALID_NUMBER,
                        "player account values must not be negative");
            }
            try {
                long totalCash = Math.addExact(availableCash, frozenCash);
                int totalShares = Math.addExact(availableShares, frozenShares);
                double totalAssets = totalCash / 100.0 + totalShares * currentPrice;
                if (!Double.isFinite(totalAssets) || totalAssets < 0) {
                    throw new ArithmeticException("invalid player total assets");
                }
                return totalAssets;
            } catch (ArithmeticException exception) {
                throw new SaveCodecException(SaveCodecException.Code.INVALID_NUMBER,
                        "player account values overflow", exception);
            }
        }
        return Double.NaN;
    }

    private static String normalizeDisplayName(String value) {
        if (value == null) return null;
        String normalized = value.strip();
        if (normalized.isEmpty()) return null;
        if (normalized.codePointCount(0, normalized.length()) > MAX_DISPLAY_NAME_LENGTH
                || normalized.codePoints().anyMatch(Character::isISOControl)) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD,
                    "displayName is invalid");
        }
        return normalized;
    }

    private static int requiredInt(JsonNode object, String field) {
        JsonNode node = object.get(field);
        if (node == null || !node.isIntegralNumber() || !node.canConvertToInt()) invalidNumber(field);
        return node.intValue();
    }

    private static long requiredLong(JsonNode object, String field) {
        JsonNode node = object.get(field);
        if (node == null || !node.isIntegralNumber() || !node.canConvertToLong()) invalidNumber(field);
        return node.longValue();
    }

    private static Instant parseInstant(JsonNode object, String field) {
        try {
            return Instant.parse(requiredText(object, field));
        } catch (SaveCodecException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD,
                    field + " must be an ISO-8601 instant", exception);
        }
    }

    private static void invalidNumber(String field) {
        throw new SaveCodecException(SaveCodecException.Code.INVALID_NUMBER,
                field + " must be a bounded integral number");
    }

    private static SaveId parseSaveId(String value) {
        try {
            return SaveId.of(value);
        } catch (RuntimeException exception) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD,
                    "invalid saveId", exception);
        }
    }

    private static SaveId requireSaveId(SaveId saveId) {
        if (saveId == null) {
            throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD,
                    "saveId is required");
        }
        return saveId;
    }

    private void ensureWithinLimit(long bytes, String label) {
        if (bytes < 0 || bytes > maxSaveBytes || bytes > Integer.MAX_VALUE) {
            throw new SaveCodecException(SaveCodecException.Code.SAVE_TOO_LARGE,
                    label + " exceeds max save bytes " + maxSaveBytes);
        }
    }

    private static String digestHex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    /** Validates the original tree before record constructors can coerce or normalize it. */
    private static void validateSchema2Wire(JsonNode node, Type type, String path) {
        if (node == null) wireFailure(path, "required field is missing");
        if (type instanceof ParameterizedType parameterized) {
            Class<?> raw = (Class<?>) parameterized.getRawType();
            // Collection fields in the serialized snapshot are non-null; null
            // would be silently normalized to an empty collection by some DTOs.
            if (List.class.isAssignableFrom(raw) || Set.class.isAssignableFrom(raw)) {
                if (!node.isArray()) wireFailure(path, "expected array");
                int index = 0;
                for (JsonNode item : node) {
                    validateSchema2Wire(item, parameterized.getActualTypeArguments()[0],
                            path + "[" + index++ + "]");
                }
                return;
            }
            if (Map.class.isAssignableFrom(raw)) {
                if (!node.isObject()) wireFailure(path, "expected object");
                node.fields().forEachRemaining(entry -> validateSchema2Wire(entry.getValue(),
                        parameterized.getActualTypeArguments()[1], path + "." + entry.getKey()));
                return;
            }
            wireFailure(path, "unsupported parameterized continuation type");
        }
        if (!(type instanceof Class<?>)) wireFailure(path, "unsupported continuation type");
        Class<?> valueType = (Class<?>) type;
        if (node.isNull()) {
            if (valueType.isPrimitive()) wireFailure(path, "null primitive");
            return;
        }
        if (valueType == BeliefSubject.class) {
            if (!node.isObject()) wireFailure(path, "expected belief subject object");
            validateSchema2Wire(node.get("kind"), String.class, path + ".kind");
            validateSchema2Wire(node.get("stableKey"), String.class, path + ".stableKey");
            validateSchema2Wire(node.get("displayLabel"), String.class, path + ".displayLabel");
            canonicalText(node, path, "stableKey displayLabel", TextRule.STRIP_NONBLANK);
            return;
        }
        if (valueType == BeliefView.class) {
            if (!node.isObject()) wireFailure(path, "expected belief view object");
            validateSchema2Wire(node.get("ownerActorId"), String.class, path + ".ownerActorId");
            canonicalText(node, path, "ownerActorId", TextRule.STRIP_NONBLANK);
            validateSchema2Wire(node.get("observedTick"), long.class, path + ".observedTick");
            JsonNode entries = node.get("snapshots");
            if (entries == null || !entries.isArray()) wireFailure(path + ".snapshots", "expected array");
            for (JsonNode entry : entries) {
                if (!entry.isObject()) wireFailure(path + ".snapshots", "expected object entry");
                validateSchema2Wire(entry.get("key"), BeliefKey.class, path + ".snapshots.key");
                validateSchema2Wire(entry.get("snapshot"), BeliefSnapshot.class, path + ".snapshots.snapshot");
            }
            return;
        }
        if (valueType == String.class || valueType.isEnum()) {
            if (!node.isTextual()) wireFailure(path, "expected string");
            return;
        }
        if (valueType == boolean.class || valueType == Boolean.class) {
            if (!node.isBoolean()) wireFailure(path, "expected boolean");
            return;
        }
        if (valueType == long.class || valueType == Long.class || valueType == OptionalLong.class) {
            if (!node.isIntegralNumber() || !node.canConvertToLong()) wireFailure(path, "expected long integer");
            return;
        }
        if (valueType == int.class || valueType == Integer.class) {
            if (!node.isIntegralNumber() || !node.canConvertToInt()) wireFailure(path, "expected integer");
            return;
        }
        if (valueType == double.class || valueType == Double.class
                || valueType == float.class || valueType == Float.class) {
            if (!node.isNumber() && !(node.isTextual()
                    && Set.of("NaN", "Infinity", "-Infinity").contains(node.textValue()))) {
                wireFailure(path, "expected number");
            }
            return;
        }
        if (!valueType.isRecord() || !node.isObject()) wireFailure(path, "expected continuation record");
        for (RecordComponent component : valueType.getRecordComponents()) {
            validateSchema2Wire(node.get(component.getName()), component.getGenericType(),
                    path + "." + component.getName());
        }
        validateCanonicalRecordFields(node, valueType, path);
        if (valueType == StockMainAction.model.belief.BeliefUpdatePolicy.class
                || valueType == StockMainAction.model.belief.BeliefDecayPolicy.class) {
            String fieldName = valueType == StockMainAction.model.belief.BeliefUpdatePolicy.class
                    ? "categoryWeights" : "retentionByCategory";
            JsonNode weights = node.get(fieldName);
            if (!weights.isObject() || weights.size() != StockMainAction.model.belief.EvidenceCategory.values().length) {
                wireFailure(path + "." + fieldName, "all evidence categories are required");
            }
            for (var category : StockMainAction.model.belief.EvidenceCategory.values()) {
                if (!weights.has(category.name())) wireFailure(path + "." + fieldName, "missing evidence category");
            }
        }
        if (valueType == StockMainAction.model.strategy.TacticalAssessment.class) {
            double confidence = node.get("confidence").doubleValue();
            double ratio = node.get("quantityRatio").doubleValue();
            int offset = node.get("priceOffsetTicks").intValue();
            String reason = node.get("sourceReason").isTextual() ? node.get("sourceReason").textValue() : null;
            if (!node.get("confidence").isNumber() || !Double.isFinite(confidence)
                    || confidence < 0 || confidence > 1 || !node.get("quantityRatio").isNumber()
                    || !Double.isFinite(ratio) || ratio < 0 || ratio > 0.25 || offset < -5 || offset > 5
                    || reason == null || !reason.equals(reason.strip()) || reason.length() > 240
                    || node.get("sourceAction").isNull() || node.get("orderType").isNull()
                    || node.get("actionable").booleanValue()
                            && ("HOLD".equals(node.get("sourceAction").textValue())
                                    || confidence < StockMainAction.model.strategy.TacticalAssessment.MIN_ACTIONABLE_CONFIDENCE)) {
                wireFailure(path, "tactical assessment is not in canonical range");
            }
        }
    }

    private enum TextRule { STRIP_NONBLANK, TRIM_NONBLANK, STRIP_ALLOW_EMPTY,
            STRIP_ALLOW_EMPTY_NON_NULL,
            NULLABLE_STRIP_NONBLANK, UNCHANGED_NON_NULL }

    /** Mirrors only constructors that change input; truly nullable fields remain nullable. */
    private static void validateCanonicalRecordFields(JsonNode node, Class<?> type, String path) {
        canonicalText(node, path, SCHEMA2_STRIP_NONBLANK.get(type), TextRule.STRIP_NONBLANK);
        canonicalText(node, path, SCHEMA2_TRIM_NONBLANK.get(type), TextRule.TRIM_NONBLANK);
        canonicalText(node, path, SCHEMA2_STRIP_ALLOW_EMPTY.get(type), TextRule.STRIP_ALLOW_EMPTY);
        canonicalText(node, path, SCHEMA2_STRIP_ALLOW_EMPTY_NON_NULL.get(type),
                TextRule.STRIP_ALLOW_EMPTY_NON_NULL);
        canonicalText(node, path, SCHEMA2_NULLABLE_STRIP_NONBLANK.get(type), TextRule.NULLABLE_STRIP_NONBLANK);
        canonicalText(node, path, SCHEMA2_UNCHANGED_NON_NULL.get(type), TextRule.UNCHANGED_NON_NULL);
        if (type == StockMainAction.model.agent.GoalEvidenceState.class) {
            canonicalNonNull(node, path, "lifecycle");
        } else if (type == StockMainAction.model.agent.GoalDecision.class) {
            canonicalNonNull(node, path, "tacticalSignal");
        } else if (type == StockMainAction.model.agent.GoalEvidenceAssessment.class) {
            canonicalNonNull(node, path, "supportLevel conflictState primaryAvailability "
                    + "corroboratingAvailability inversePrimaryAvailability liquidityAvailability");
            for (String name : List.of("primaryContributors", "corroboratingContributors", "excludedContributors")) {
                JsonNode items = node.get(name);
                if (items.size() > 8) wireFailure(path + "." + name, "contributors exceed canonical bound");
                for (JsonNode item : items) {
                    if (!item.isTextual() || item.textValue().isBlank()) {
                        wireFailure(path + "." + name, "contributors cannot be filtered during decode");
                    }
                }
            }
        } else if (type == StockMainAction.model.strategy.ExecutionProposal.class) {
            canonicalNonNull(node, path, "sourceAction urgency style");
        } else if (type == StockMainAction.model.bot.BotStrategyContinuationState.class) {
            canonicalNonNull(node, path, "previousAction");
        }
    }

    private static void canonicalText(JsonNode node, String path, String names, TextRule rule) {
        if (names == null) return;
        for (String name : names.split(" ")) {
            JsonNode field = node.get(name);
            if (field == null) wireFailure(path + "." + name, "expected canonical text");
            if (field.isNull()) {
                if (rule == TextRule.NULLABLE_STRIP_NONBLANK) continue;
                wireFailure(path + "." + name,
                        rule == TextRule.STRIP_ALLOW_EMPTY_NON_NULL
                                ? "canonical value cannot be null" : "expected canonical text");
            }
            if (!field.isTextual()) wireFailure(path + "." + name, "expected canonical text");
            String value = field.textValue();
            String normalized = rule == TextRule.TRIM_NONBLANK ? value.trim()
                    : rule == TextRule.UNCHANGED_NON_NULL ? value : value.strip();
            if (!value.equals(normalized)
                    || normalized.isEmpty() && (rule == TextRule.STRIP_NONBLANK
                            || rule == TextRule.TRIM_NONBLANK || rule == TextRule.NULLABLE_STRIP_NONBLANK)) {
                wireFailure(path + "." + name, "text is not in canonical form");
            }
        }
    }

    private static void canonicalNonNull(JsonNode node, String path, String names) {
        for (String name : names.split(" ")) {
            if (!node.hasNonNull(name)) wireFailure(path + "." + name, "canonical value cannot be null");
        }
    }

    private static void wireFailure(String path, String reason) {
        throw new SaveCodecException(SaveCodecException.Code.INVALID_FIELD, path + ": " + reason);
    }

    private static final class BeliefSubjectSerializer extends StdSerializer<BeliefSubject> {
        private BeliefSubjectSerializer() { super(BeliefSubject.class); }

        @Override
        public void serialize(BeliefSubject value, JsonGenerator generator,
                SerializerProvider provider) throws IOException {
            generator.writeStartObject();
            generator.writeStringField("kind", value.kind().name());
            generator.writeStringField("stableKey", value.stableKey());
            generator.writeStringField("displayLabel", value.displayLabel());
            generator.writeEndObject();
        }
    }

    private static final class BeliefSubjectDeserializer extends StdDeserializer<BeliefSubject> {
        private BeliefSubjectDeserializer() { super(BeliefSubject.class); }

        @Override
        public BeliefSubject deserialize(JsonParser parser, DeserializationContext context)
                throws IOException {
            JsonNode node = context.readTree(parser);
            if (node == null || !node.isObject() || !node.hasNonNull("kind")
                    || !node.hasNonNull("stableKey")) {
                throw JsonMappingException.from(parser, "invalid belief subject");
            }
            try {
                BeliefSubjectKind kind = BeliefSubjectKind.valueOf(node.get("kind").asText());
                String label = node.hasNonNull("displayLabel") ? node.get("displayLabel").asText() : null;
                return BeliefSubject.of(kind, node.get("stableKey").asText(), label);
            } catch (RuntimeException exception) {
                throw JsonMappingException.from(parser, "invalid belief subject");
            }
        }
    }

    private static final class BeliefViewSerializer extends StdSerializer<BeliefView> {
        private BeliefViewSerializer() { super(BeliefView.class); }

        @Override
        public void serialize(BeliefView value, JsonGenerator generator,
                SerializerProvider provider) throws IOException {
            generator.writeStartObject();
            generator.writeStringField("ownerActorId", value.ownerActorId());
            generator.writeNumberField("observedTick", value.observedTick());
            generator.writeArrayFieldStart("snapshots");
            for (Map.Entry<BeliefKey, BeliefSnapshot> entry : value.snapshots().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey(
                            java.util.Comparator.comparing(BeliefKey::qualifiedId))).toList()) {
                generator.writeStartObject();
                generator.writeObjectField("key", entry.getKey());
                generator.writeObjectField("snapshot", entry.getValue());
                generator.writeEndObject();
            }
            generator.writeEndArray();
            generator.writeEndObject();
        }
    }

    private static final class BeliefViewDeserializer extends StdDeserializer<BeliefView> {
        private BeliefViewDeserializer() { super(BeliefView.class); }

        @Override
        public BeliefView deserialize(JsonParser parser, DeserializationContext context)
                throws IOException {
            JsonNode node = context.readTree(parser);
            if (node == null || !node.isObject() || !node.hasNonNull("ownerActorId")
                    || !node.has("observedTick") || !node.get("observedTick").canConvertToLong()
                    || !node.has("snapshots") || !node.get("snapshots").isArray()) {
                throw JsonMappingException.from(parser, "invalid belief view");
            }
            ObjectMapper objectMapper = (ObjectMapper) parser.getCodec();
            Map<BeliefKey, BeliefSnapshot> snapshots = new LinkedHashMap<>();
            for (JsonNode entry : node.get("snapshots")) {
                if (!entry.isObject() || !entry.hasNonNull("key") || !entry.hasNonNull("snapshot")) {
                    throw JsonMappingException.from(parser, "invalid belief view entry");
                }
                BeliefKey key = objectMapper.treeToValue(entry.get("key"), BeliefKey.class);
                BeliefSnapshot snapshot = objectMapper.treeToValue(entry.get("snapshot"), BeliefSnapshot.class);
                if (!key.equals(snapshot.key()) || snapshots.putIfAbsent(key, snapshot) != null) {
                    throw JsonMappingException.from(parser, "duplicate or mismatched belief view entry");
                }
            }
            try {
                return new BeliefView(node.get("ownerActorId").asText(),
                        node.get("observedTick").longValue(), snapshots);
            } catch (RuntimeException exception) {
                throw JsonMappingException.from(parser, "invalid belief view");
            }
        }
    }

    private static final class OptionalLongSerializer extends StdSerializer<OptionalLong> {
        private OptionalLongSerializer() { super(OptionalLong.class); }

        @Override
        public void serialize(OptionalLong value, JsonGenerator generator,
                SerializerProvider provider) throws IOException {
            if (value.isPresent()) generator.writeNumber(value.getAsLong());
            else generator.writeNull();
        }
    }

    private static final class OptionalLongDeserializer extends StdDeserializer<OptionalLong> {
        private OptionalLongDeserializer() { super(OptionalLong.class); }

        @Override
        public OptionalLong deserialize(JsonParser parser, DeserializationContext context)
                throws IOException {
            if (parser.currentToken() != JsonToken.VALUE_NUMBER_INT) {
                throw JsonMappingException.from(parser, "optional long must be an integer or null");
            }
            return OptionalLong.of(parser.getLongValue());
        }

        @Override
        public OptionalLong getNullValue(DeserializationContext context) {
            return OptionalLong.empty();
        }
    }

    public record EncodedSave(
            SaveId saveId,
            byte[] bytes,
            long payloadBytes,
            long logicalTick,
            Instant savedAt) {
        public EncodedSave {
            saveId = Objects.requireNonNull(saveId, "saveId");
            bytes = bytes.clone();
            savedAt = Objects.requireNonNull(savedAt, "savedAt");
            if (payloadBytes < 0 || logicalTick < 0) throw new IllegalArgumentException("invalid encoded save");
        }

        @Override
        public byte[] bytes() {
            return bytes.clone();
        }
    }

    public record DecodedSave(
            SaveId saveId,
            String buildVersion,
            int envelopeVersion,
            int snapshotSchemaVersion,
            Instant createdAt,
            Instant savedAt,
            long logicalTick,
            long payloadBytes,
            GameSessionSnapshot snapshot) {
        public DecodedSave {
            saveId = Objects.requireNonNull(saveId, "saveId");
            buildVersion = Objects.requireNonNull(buildVersion, "buildVersion");
            createdAt = Objects.requireNonNull(createdAt, "createdAt");
            savedAt = Objects.requireNonNull(savedAt, "savedAt");
            snapshot = Objects.requireNonNull(snapshot, "snapshot");
            if (envelopeVersion <= 0 || snapshotSchemaVersion <= 0
                    || logicalTick < 0 || payloadBytes < 0) {
                throw new IllegalArgumentException("invalid decoded save");
            }
        }
    }

    /** Envelope metadata used by the read-only Save Manager inventory path. */
    public record SaveMetadata(
            SaveId saveId,
            String displayName,
            String buildVersion,
            Instant createdAt,
            Instant savedAt,
            long logicalTick,
            String symbol,
            String activeMode,
            double playerTotalAssets,
            int snapshotSchemaVersion) {
        public SaveMetadata {
            saveId = Objects.requireNonNull(saveId, "saveId");
            displayName = displayName == null ? "" : displayName.strip();
            buildVersion = Objects.requireNonNull(buildVersion, "buildVersion");
            createdAt = Objects.requireNonNull(createdAt, "createdAt");
            savedAt = Objects.requireNonNull(savedAt, "savedAt");
            symbol = Objects.requireNonNull(symbol, "symbol");
            activeMode = Objects.requireNonNull(activeMode, "activeMode");
            if (logicalTick < 0 || snapshotSchemaVersion <= 0
                    || !Double.isNaN(playerTotalAssets)
                    && (!Double.isFinite(playerTotalAssets) || playerTotalAssets < 0)) {
                throw new IllegalArgumentException("invalid save metadata");
            }
        }
    }
}
