package StockMainAction.persistence.codec;

import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.time.Instant;

/** Test-source helpers for schema-2 codec fixtures and malformed-wire mutations. */
public final class Schema2CodecValidationBridge {
    private Schema2CodecValidationBridge() { }

    public static GameSessionSaveCodec.EncodedSave encode(
            GameSessionSaveCodec codec, GameSessionSnapshot snapshot,
            SaveId saveId, Instant savedAt) {
        if (snapshot.schemaVersion() != GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2) {
            throw new IllegalArgumentException("schema 2 snapshot is required");
        }
        return codec.encode(snapshot, saveId, savedAt, null);
    }

    public static GameSessionSaveCodec.DecodedSave decode(
            GameSessionSaveCodec codec, byte[] bytes) {
        GameSessionSaveCodec.DecodedSave decoded = codec.decode(bytes);
        if (decoded.snapshotSchemaVersion() != GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2) {
            throw new IllegalArgumentException("schema 2 save is required");
        }
        return decoded;
    }

    public static byte[] omitExtension(GameSessionSaveCodec codec, byte[] bytes) throws Exception {
        ObjectNode root = (ObjectNode) codec.mapperForTests().readTree(bytes);
        ObjectNode payload = (ObjectNode) root.get("payload");
        payload.remove("laoWangDepthV2Continuation");
        return resign(codec, root, payload);
    }

    public static byte[] setExtensionVersion(
            GameSessionSaveCodec codec, byte[] bytes, int version) throws Exception {
        ObjectNode root = (ObjectNode) codec.mapperForTests().readTree(bytes);
        ObjectNode payload = (ObjectNode) root.get("payload");
        ((ObjectNode) payload.get("laoWangDepthV2Continuation")).put("version", version);
        return resign(codec, root, payload);
    }

    /** Mutations are re-signed so the test reaches the raw schema-2 validator. */
    public static byte[] corruptNestedField(GameSessionSaveCodec codec, byte[] bytes,
            String corruption) throws Exception {
        ObjectNode root = (ObjectNode) codec.mapperForTests().readTree(bytes);
        ObjectNode payload = (ObjectNode) root.get("payload");
        ObjectNode state = (ObjectNode) payload.path("laoWangDepthV2Continuation").path("state");
        ObjectNode belief = (ObjectNode) state.path("beliefState");
        switch (corruption) {
            case "nullCompatibilityHistory" -> ((ObjectNode) state.path("compatibilityState"))
                    .putNull("goalHistory");
            case "nullGoalAwareHistory" -> ((ObjectNode) state.path("goalAwareState"))
                    .putNull("goalHistory");
            case "nullLifecycleCooldown" -> ((ObjectNode) state.path("lifecycleState"))
                    .putNull("sameDirectionCooldownUntil");
            case "nullLifecycleCurrentGoalId" -> ((ObjectNode) state.path("lifecycleState"))
                    .putNull("currentGoalId");
            case "nullRiskStateTrackedGoalId" -> ((ObjectNode) state.path("goalAwareState").path("riskState"))
                    .putNull("trackedGoalId");
            case "nullActorRuntimePhase" -> ((ObjectNode) ((com.fasterxml.jackson.databind.node.ArrayNode)
                    payload.path("actorRuntimes")).get(0)).putNull("phase");
            case "nullOwnExecutionReason" -> {
                ObjectNode observation = ((com.fasterxml.jackson.databind.node.ArrayNode)
                        belief.path("currentTickQueue")).addObject();
                observation.put("tick", 0L);
                observation.put("kind", "ACCEPTED");
                observation.put("side", "BUY");
                observation.put("type", "LIMIT");
                observation.put("price", 10.0);
                observation.put("volume", 1);
                observation.put("accepted", true);
                observation.putNull("reason");
            }
            case "paddedCompatibilityActorId" -> ((ObjectNode) state.path("compatibilityState"))
                    .put("actorId", " " + state.path("compatibilityState").path("actorId").asText() + " ");
            case "paddedCompatibilitySymbol" -> ((ObjectNode) state.path("compatibilityState"))
                    .put("symbol", " " + state.path("compatibilityState").path("symbol").asText() + " ");
            case "missingNullable" -> ((ObjectNode) state.path("supportState").path("snapshot"))
                    .remove("lastExecution");
            case "decimalObservedTick" -> ((ObjectNode) belief.path("currentView"))
                    .put("observedTick", 0.5);
            case "missingSubjectLabel", "nonstrSubjectKey", "paddedSubjectLabel" -> {
                var entries = (com.fasterxml.jackson.databind.node.ArrayNode)
                        belief.path("currentView").path("snapshots");
                ObjectNode entry = entries.addObject();
                ObjectNode key = entry.putObject("key");
                ObjectNode subject = key.putObject("subject");
                subject.put("kind", "ACTOR");
                if (corruption.equals("missingSubjectLabel")) {
                    subject.put("stableKey", "actor.test");
                } else if (corruption.equals("paddedSubjectLabel")) {
                    subject.put("stableKey", "actor.test");
                    subject.put("displayLabel", " Actor Test ");
                } else {
                    subject.putArray("stableKey").add("actor.test");
                    subject.putNull("displayLabel");
                }
                key.putNull("proposition");
                entry.putNull("snapshot");
            }
            case "tacticalClamp" -> {
                ObjectNode trace = ((ObjectNode) state.path("supportState").path("snapshot"))
                        .putObject("lastDecision");
                trace.put("tick", 0);
                trace.putNull("goal");
                ObjectNode tactical = trace.putObject("tacticalAssessment");
                tactical.put("bias", "NEUTRAL");
                tactical.put("actionable", false);
                tactical.put("confidence", 1.5);
                tactical.put("sourceAction", "HOLD");
                tactical.put("sourceReason", "test");
                tactical.put("orderType", "LIMIT");
                tactical.put("quantityRatio", 0.0);
                tactical.put("priceOffsetTicks", 0);
                tactical.put("observedTick", 0);
                trace.putNull("riskAssessment");
                trace.putNull("proposal");
                trace.put("sourceEvaluated", false);
                trace.put("goalAwarePath", false);
            }
            case "beliefPolicy" -> ((ObjectNode) belief.path("engineContinuation").path("updatePolicy"))
                    .put("scoreCap", 0.5);
            case "coordinatorStreak" -> ((ObjectNode) state.path("goalAwareState").path("coordinatorState"))
                    .put("supportStreak", 1);
            case "projectionRisk" -> {
                for (JsonNode projection : payload.path("goalBeliefRisk")) {
                    if ("actor.lao_wang".equals(projection.path("actorId").asText())) {
                        ((ObjectNode) projection.path("risk")).put("stableTicks", 1);
                    }
                }
            }
            case "schema2TrackingOrphan" -> {
                for (JsonNode runtimeNode : payload.path("actorRuntimes")) {
                    ObjectNode continuation = (ObjectNode) runtimeNode.path("continuation");
                    if (continuation != null && continuation.isObject()) {
                        ((ObjectNode) continuation.path("trackedOrderAgesMillis"))
                                .put("missing-filled-order", 0L);
                        break;
                    }
                }
            }
            default -> throw new IllegalArgumentException("unknown corruption " + corruption);
        }
        return resign(codec, root, payload);
    }

    private static byte[] resign(GameSessionSaveCodec codec, ObjectNode root,
            JsonNode payload) throws Exception {
        byte[] payloadBytes = codec.mapperForTests().writeValueAsBytes(payload);
        root.put("payloadBytes", payloadBytes.length);
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(payloadBytes);
        ((ObjectNode) root.get("integrity")).put("digest", HexFormat.of().formatHex(digest));
        return codec.mapperForTests().writeValueAsBytes(root);
    }
}
