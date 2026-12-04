package StockMainAction.model;

import StockMainAction.model.account.AccountLedger;
import StockMainAction.model.account.AccountMutationResult;
import StockMainAction.model.account.AccountOperation;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;

public class CareerParticipantAccountOwnerBinaryCodecTest {
    @Test
    public void revisionThreeRoundTripsTradeLinksAndRejectsRevisionTwoBytes() {
        CareerParticipantAccountOwnerSnapshot source = snapshotWithPlayerBuyLink();

        byte[] encoded = CareerParticipantAccountOwnerBinaryCodec.encode(source);
        CareerParticipantAccountOwnerSnapshot decoded =
                CareerParticipantAccountOwnerBinaryCodec.decode(encoded);

        assertEquals(3, decoded.revision());
        CareerParticipantAccountOwnerSnapshot.ParticipantAccount player =
                decoded.participantAccounts().stream()
                        .filter(account -> account.role()
                                == CareerParticipantAccountOwnerSnapshot.ParticipantRole.PLAYER)
                        .findFirst().orElseThrow();
        assertEquals(List.of(new AccountLedger.CareerTradeAuditLink(
                1, 17, AccountLedger.CareerTradeSide.BUY)),
                player.careerTradeAuditLinks());
        assertNotNull(CareerParticipantAccountOwnerBinaryCodec.encode(decoded));

        byte[] oldSchemaBytes = encoded.clone();
        ByteBuffer.wrap(oldSchemaBytes).putInt(4, 2);
        try {
            CareerParticipantAccountOwnerBinaryCodec.decode(oldSchemaBytes);
            fail("Expected the previous account schema to be rejected");
        } catch (IllegalArgumentException expected) {
            // Old slot-5 account bytes are not migrated by inference.
        }
    }

    private static CareerParticipantAccountOwnerSnapshot snapshotWithPlayerBuyLink() {
        AccountSnapshot before = new AccountSnapshot(100_000, 0, 0, 0);
        AccountSnapshot after = new AccountSnapshot(90_000, 0, 1, 0);
        AccountMutationResult playerTrade = new AccountMutationResult(1,
                AccountOperation.SETTLE_MARKET_BUY, true, null, before, after);
        List<CareerParticipantAccountOwnerSnapshot.ParticipantAccount> accounts =
                new ArrayList<>(CareerParticipantAccountOwnerSnapshot.PARTICIPANT_COUNT_V1);
        for (CareerParticipantAccountOwnerSnapshot.ParticipantRole role
                : CareerParticipantAccountOwnerSnapshot.ParticipantRole.values()) {
            for (int ordinal = 1; ordinal <= role.count(); ordinal++) {
                boolean player = role
                        == CareerParticipantAccountOwnerSnapshot.ParticipantRole.PLAYER;
                accounts.add(new CareerParticipantAccountOwnerSnapshot.ParticipantAccount(
                        role.participantId(ordinal),
                        "ACCOUNT:" + role.participantId(ordinal), role, ordinal,
                        player ? after : new AccountSnapshot(0, 0, 0, 0),
                        player ? 1 : 0, 0, List.of(), player ? 1 : 0,
                        player ? 1 : 0, false,
                        player ? List.of(playerTrade) : List.of(),
                        player ? List.of(new AccountLedger.CareerTradeAuditLink(
                                1, 17, AccountLedger.CareerTradeSide.BUY)) : List.of()));
            }
        }
        GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit.CaptureIdentity identity =
                new GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit.CaptureIdentity(
                        CareerId.newCareer(), 1, 1, CareerTradingPhase.INTRADAY, 0, 1, 0);
        return new CareerParticipantAccountOwnerSnapshot(identity, accounts);
    }
}
