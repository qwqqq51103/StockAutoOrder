package StockMainAction.persistence.codec;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.Schema2SnapshotValidationBridge;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.HexFormat;
import org.junit.Test;

/** V1/V2 wire-format and unsupported-schema codec coverage. */
public class GameSessionSaveCodecTest {
    private static final Instant SAVED_AT = Instant.parse("2026-09-20T12:34:56Z");

    @Test
    public void realSnapshotRoundTripsSemanticallyAndRepeatedEncodingIsDeterministic() {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        try (StockMarketModel model = new StockMarketModel(42L, java.time.Clock.fixed(
                Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC))) {
            for (int i = 0; i < 25; i++) model.runSimulationTick();
            GameSessionSnapshot snapshot = model.captureSnapshot();

            GameSessionSaveCodec.EncodedSave first = codec.encode(snapshot,
                    SaveId.of("checkpoint-42"), SAVED_AT);
            GameSessionSaveCodec.EncodedSave second = codec.encode(snapshot,
                    SaveId.of("checkpoint-42"), SAVED_AT);
            GameSessionSaveCodec.DecodedSave decoded = codec.decode(first.bytes());

            assertTrue(first.bytes().length > first.payloadBytes());
            assertTrue(Arrays.equals(first.bytes(), second.bytes()));
            assertEquals(snapshot.semanticFingerprint(), decoded.snapshot().semanticFingerprint());
            assertEquals(snapshot.session().tick(), decoded.logicalTick());
            assertEquals(first.payloadBytes(), decoded.payloadBytes());
            assertTrue(new String(first.bytes(), StandardCharsets.UTF_8).contains("\"NaN\""));
        }
    }

    @Test
    public void inspectReadsDisplayMetadataWithoutDeserializingRestoreState() {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        try (StockMarketModel model = new StockMarketModel(42L, java.time.Clock.fixed(
                Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC))) {
            for (int i = 0; i < 3; i++) model.runSimulationTick();
            GameSessionSaveCodec.EncodedSave encoded = codec.encode(model.captureSnapshot(),
                    SaveId.of("friendly"), SAVED_AT, "我的第一局");

            GameSessionSaveCodec.SaveMetadata metadata = codec.inspect(encoded.bytes());

            assertEquals(SaveId.of("friendly"), metadata.saveId());
            assertEquals("我的第一局", metadata.displayName());
            assertEquals(3L, metadata.logicalTick());
            assertEquals(model.getStock().getName(), metadata.symbol());
            assertTrue(metadata.playerTotalAssets() >= 0);
            assertEquals(1, metadata.snapshotSchemaVersion());
        }
    }

    @Test
    public void publicCodecRoundTripsSchemaTwoAndInspectReadsMetadata() {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        try (StockMarketModel model = new StockMarketModel(42L, java.time.Clock.fixed(
                Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC))) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            GameSessionSnapshot snapshot = Schema2SnapshotValidationBridge.capture(model);
            GameSessionSaveCodec.EncodedSave encoded = codec.encode(snapshot,
                    SaveId.of("v2-inspect"), SAVED_AT);
            byte[] bytes = encoded.bytes();

            GameSessionSaveCodec.SaveMetadata metadata = codec.inspect(bytes);
            GameSessionSaveCodec.DecodedSave decoded = codec.decode(bytes);

            assertEquals(2, metadata.snapshotSchemaVersion());
            assertEquals(2, decoded.snapshotSchemaVersion());
            assertEquals(snapshot.semanticFingerprint(), decoded.snapshot().semanticFingerprint());
            assertEquals(snapshot.session().tick(), decoded.logicalTick());
        }
    }

    @Test
    public void unknownEnvelopeFieldIsIgnoredButMissingRequiredFieldIsRejected() throws Exception {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        byte[] original = encoded(codec);
        ObjectMapper mapper = codec.mapperForTests();

        ObjectNode withUnknown = (ObjectNode) mapper.readTree(original);
        withUnknown.put("futureEnvelopeField", "ignored");
        assertEquals(1, codec.decode(mapper.writeValueAsBytes(withUnknown)).envelopeVersion());

        ObjectNode missingPayload = (ObjectNode) mapper.readTree(original);
        missingPayload.remove("payload");
        expectCode(codec, mapper.writeValueAsBytes(missingPayload),
                SaveCodecException.Code.MISSING_REQUIRED_FIELD);
    }

    @Test
    public void corruptionTruncationWrongMagicAndUnknownEnumFailClosed() throws Exception {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        byte[] original = encoded(codec);
        ObjectMapper mapper = codec.mapperForTests();

        byte[] corrupted = original.clone();
        corrupted[corrupted.length - 2] = (byte) (corrupted[corrupted.length - 2] ^ 0x01);
        expectCode(codec, corrupted, SaveCodecException.Code.INVALID_FORMAT,
                SaveCodecException.Code.INTEGRITY_CHECK_FAILED);

        expectCode(codec, Arrays.copyOf(original, original.length / 2),
                SaveCodecException.Code.INVALID_FORMAT,
                SaveCodecException.Code.INTEGRITY_CHECK_FAILED);

        ObjectNode wrongMagic = (ObjectNode) mapper.readTree(original);
        wrongMagic.put("formatMagic", "OTHER_FORMAT");
        expectCode(codec, mapper.writeValueAsBytes(wrongMagic), SaveCodecException.Code.INVALID_MAGIC);

        ObjectNode unknownEnum = (ObjectNode) mapper.readTree(original);
        ((ObjectNode) unknownEnum.get("payload").get("goalBeliefRisk").get(0)
                .get("goalEvidence")).put("lastDecisionOperation", "UNKNOWN_OPERATION");
        byte[] changedPayload = mapper.writeValueAsBytes(unknownEnum.get("payload"));
        unknownEnum.put("payloadBytes", changedPayload.length);
        ((ObjectNode) unknownEnum.get("integrity")).put("digest",
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(changedPayload)));
        expectCode(codec, mapper.writeValueAsBytes(unknownEnum),
                SaveCodecException.Code.INVALID_SNAPSHOT, SaveCodecException.Code.INVALID_ENUM);
    }

    @Test
    public void unsupportedVersionsAndOversizedPayloadAreRejected() throws Exception {
        GameSessionSaveCodec codec = new GameSessionSaveCodec(1024 * 1024);
        byte[] original = encoded(codec);
        ObjectMapper mapper = codec.mapperForTests();

        ObjectNode futureEnvelope = (ObjectNode) mapper.readTree(original);
        futureEnvelope.put("envelopeVersion", 2);
        expectCode(codec, mapper.writeValueAsBytes(futureEnvelope),
                SaveCodecException.Code.UNSUPPORTED_ENVELOPE_VERSION);

        ObjectNode futureSchema = (ObjectNode) mapper.readTree(original);
        futureSchema.put("snapshotSchemaVersion", 3);
        expectCode(codec, mapper.writeValueAsBytes(futureSchema),
                SaveCodecException.Code.UNSUPPORTED_SNAPSHOT_VERSION);

        GameSessionSaveCodec tiny = new GameSessionSaveCodec(32);
        expectCode(tiny, original, SaveCodecException.Code.SAVE_TOO_LARGE);
    }

    @Test
    public void schemaTwoRejectsNullCollectionsBeforeConstructorsNormalizeThem() throws Exception {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        try (StockMarketModel model = new StockMarketModel(42L, java.time.Clock.fixed(
                Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC))) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            GameSessionSnapshot snapshot = Schema2SnapshotValidationBridge.capture(model);
            byte[] bytes = Schema2CodecValidationBridge.encode(codec, snapshot,
                    SaveId.of("v2-null-collections"), SAVED_AT).bytes();
            // The unmodified payload includes legitimate nullable record fields.
            Schema2CodecValidationBridge.decode(codec, bytes);
            for (String corruption : new String[] {"nullCompatibilityHistory",
                    "nullGoalAwareHistory", "nullLifecycleCooldown"}) {
                byte[] malformed = Schema2CodecValidationBridge.corruptNestedField(codec, bytes, corruption);
                try {
                    Schema2CodecValidationBridge.decode(codec, malformed);
                    fail("schema 2 must reject a null collection before DTO construction: " + corruption);
                } catch (SaveCodecException expected) {
                    assertEquals(corruption, SaveCodecException.Code.INVALID_FIELD, expected.code());
                    assertTrue(corruption, expected.getMessage().contains(
                            corruption.equals("nullLifecycleCooldown") ? "sameDirectionCooldownUntil" : "goalHistory"));
                }
            }
        }
    }

    private static byte[] encoded(GameSessionSaveCodec codec) {
        try (StockMarketModel model = new StockMarketModel(42L, java.time.Clock.fixed(
                Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC))) {
            model.runSimulationTick();
            return codec.encode(model.captureSnapshot(), SaveId.of("test-slot"), SAVED_AT).bytes();
        }
    }

    private static void expectCode(GameSessionSaveCodec codec, byte[] bytes,
            SaveCodecException.Code... accepted) {
        try {
            codec.decode(bytes);
            fail("expected codec failure");
        } catch (SaveCodecException exception) {
            for (SaveCodecException.Code code : accepted) {
                if (code == exception.code()) return;
            }
            fail("unexpected codec code: " + exception.code());
        }
    }
}
