package StockMainAction.model;

import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot;
import StockMainAction.application.intelligence.SimulationOwnedPublicIntelligenceJournal.CareerOwnerState;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.List;
import java.util.Objects;

/**
 * Detached five-owner cut with a narrowly-scoped proof for the trusted journal's
 * post-install L1/L2 producer-transition archive prefix.
 */
public final class CareerPublicIntelligenceFiveOwnerCaptureCut {
    private static final List<String> INCLUDED_OWNERS = List.of(
            "CAREER_ROOT_PUBLIC_INTELLIGENCE/PRIMARY",
            "PLAYER_COMMITTED_TRADE/PLAYER_PRIMARY",
            "CAREER_PARTICIPANT_ACCOUNT_LEDGER/CAREER_ROSTER",
            "CAREER_ORDER_BOOK/CAREER_ORDER_BOOK",
            "PLAYER_LIMIT_ORDER/PLAYER_PRIMARY");

    public enum TransitionCompleteness {
        POST_INSTALL_PRODUCER_TRANSITIONS_COMPLETE
    }

    public enum BaselineSource { TRUSTED_JOURNAL_INSTALL }

    /** Evidence describes the producer/archive prefix only, not general history coverage. */
    public static final class TransitionArchiveEvidence {
        private final TransitionCompleteness completeness;
        private final BaselineSource baselineSource;
        private final long coverageStartTick;
        private final long capturedThroughTick;
        private final long coveredTickDelta;
        private final long l1EvaluationCount;
        private final long l2EvaluationCount;
        private final long productionPassCount;
        private final long sourceConfirmedHighWater;
        private final long archiveHighWater;
        private final CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome lastPassOutcome;
        private final boolean terminalPreparedPassWasMutationFree;

        private TransitionArchiveEvidence(TransitionCompleteness completeness,
                BaselineSource baselineSource, long coverageStartTick, long capturedThroughTick,
                long coveredTickDelta, long l1EvaluationCount, long l2EvaluationCount,
                long productionPassCount, long sourceConfirmedHighWater, long archiveHighWater,
                CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome lastPassOutcome,
                boolean terminalPreparedPassWasMutationFree) {
            this.completeness = Objects.requireNonNull(completeness, "completeness");
            this.baselineSource = Objects.requireNonNull(baselineSource, "baselineSource");
            this.coverageStartTick = coverageStartTick;
            this.capturedThroughTick = capturedThroughTick;
            this.coveredTickDelta = coveredTickDelta;
            this.l1EvaluationCount = l1EvaluationCount;
            this.l2EvaluationCount = l2EvaluationCount;
            this.productionPassCount = productionPassCount;
            this.sourceConfirmedHighWater = sourceConfirmedHighWater;
            this.archiveHighWater = archiveHighWater;
            this.lastPassOutcome = Objects.requireNonNull(lastPassOutcome, "lastPassOutcome");
            this.terminalPreparedPassWasMutationFree = terminalPreparedPassWasMutationFree;
            if (coverageStartTick < 0L || capturedThroughTick < coverageStartTick
                    || coveredTickDelta != capturedThroughTick - coverageStartTick
                    || l1EvaluationCount < 0L || l2EvaluationCount < 0L
                    || productionPassCount < 0L || sourceConfirmedHighWater < 0L
                    || archiveHighWater < 0L) {
                throw new IllegalArgumentException("Career transition completeness evidence is invalid");
            }
        }

        public TransitionCompleteness completeness() { return completeness; }
        public BaselineSource baselineSource() { return baselineSource; }
        public long coverageStartTick() { return coverageStartTick; }
        public long capturedThroughTick() { return capturedThroughTick; }
        public long coveredTickDelta() { return coveredTickDelta; }
        public long l1EvaluationCount() { return l1EvaluationCount; }
        public long l2EvaluationCount() { return l2EvaluationCount; }
        public long productionPassCount() { return productionPassCount; }
        public long sourceConfirmedHighWater() { return sourceConfirmedHighWater; }
        public long archiveHighWater() { return archiveHighWater; }
        public CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome lastPassOutcome() {
            return lastPassOutcome;
        }
        public boolean terminalPreparedPassWasMutationFree() {
            return terminalPreparedPassWasMutationFree;
        }
    }

    private final CareerPublicIntelligenceOwnerSnapshot publicIntelligence;
    private final CareerLimitHistoryFourOwnerCaptureCut existingOwners;
    private final TransitionArchiveEvidence transitionArchiveEvidence;

    CareerPublicIntelligenceFiveOwnerCaptureCut(
            CareerPublicIntelligenceOwnerSnapshot publicIntelligence,
            CareerLimitHistoryFourOwnerCaptureCut existingOwners) {
        this.publicIntelligence = Objects.requireNonNull(
                publicIntelligence, "publicIntelligence");
        this.existingOwners = Objects.requireNonNull(existingOwners, "existingOwners");
        this.transitionArchiveEvidence = validateAndDeriveEvidence(
                publicIntelligence, existingOwners);
    }

    public CareerPublicIntelligenceOwnerSnapshot publicIntelligence() {
        return publicIntelligence;
    }

    public CareerLimitHistoryFourOwnerCaptureCut existingOwners() {
        return existingOwners;
    }

    public TransitionArchiveEvidence transitionArchiveEvidence() {
        return transitionArchiveEvidence;
    }

    public List<String> includedOwners() { return INCLUDED_OWNERS; }

    public CareerCommittedTradeOrderBookAccountCaptureCut.ProductionContinuity
            productionContinuity() {
        return CareerCommittedTradeOrderBookAccountCaptureCut.ProductionContinuity.UNKNOWN_UNPROVEN;
    }

    public CareerCommittedTradeOrderBookAccountCaptureCut.ContinuationCoverage
            continuationCoverage() {
        return CareerCommittedTradeOrderBookAccountCaptureCut.ContinuationCoverage.INCOMPLETE;
    }

    private static TransitionArchiveEvidence validateAndDeriveEvidence(
            CareerPublicIntelligenceOwnerSnapshot intelligence,
            CareerLimitHistoryFourOwnerCaptureCut existingOwners) {
        CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity tradeIdentity =
                existingOwners.captureIdentity();
        CareerPublicIntelligenceOwnerSnapshot.CaptureStamp stamp = intelligence.stamp();
        if (tradeIdentity.origin()
                        != CareerCommittedPlayerTradeHistoryOwnerSnapshot.Origin.TRUSTED_FACTORY
                || !stamp.careerId().equals(tradeIdentity.careerId())
                || stamp.generation() != tradeIdentity.generation()
                || stamp.day() != tradeIdentity.day()
                || stamp.phase() != tradeIdentity.phase()
                || stamp.tradingTicksCompleted() != tradeIdentity.tradingTicksCompleted()
                || stamp.phaseEpoch() != tradeIdentity.phaseEpoch()
                || stamp.simulationTick() != tradeIdentity.simulationTick()
                || !stamp.symbol().equals(tradeIdentity.symbol())
                || stamp.journalGeneration() != tradeIdentity.generation()) {
            throw new IllegalArgumentException("Career five-owner capture stamps differ");
        }

        CareerOwnerState journal = intelligence.journal();
        CareerPublicIntelligenceOwnerSnapshot.TransitionArchiveState archive =
                intelligence.transitionArchive();
        CareerPublicIntelligenceOwnerSnapshot.TransitionArchiveMetadata metadata = archive.metadata();
        long tick = stamp.simulationTick();
        long baseline = intelligence.coverageStartTick();
        long delta = Math.subtractExact(tick, baseline);
        long sourceHighWater = journal.sourceConfirmedHighWater();
        long archiveHighWater = metadata.archiveHighWater();

        if (delta < 0L || journal.lastProducedSimulationTick() != tick
                || journal.sourceConfirmedHighWater() != journal.nextSequence()
                || archiveHighWater != sourceHighWater
                || archive.entries().size() != archiveHighWater
                || metadata.activePassStamp() != 0L
                || metadata.failureAuthorityOutstanding()
                || metadata.candidatePending()
                || metadata.pendingCandidateSequence() != 0L
                || metadata.pendingCandidatePassStamp() != 0L
                || metadata.lastPassOutcome()
                        == CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome.RESERVED
                || metadata.lastPassOutcome()
                        == CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome.IN_DOUBT) {
            throw new IllegalArgumentException(
                    "Career post-install producer/archive prefix is not confirmed");
        }

        boolean preparedPassWasMutationFree = metadata.lastPassOutcome()
                == CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome.PREVENTED;
        if (preparedPassWasMutationFree && metadata.lastPreparationStamp() <= 0L) {
            throw new IllegalArgumentException(
                    "Career prevented archive pass has no trusted preparation stamp");
        }

        if (delta == 0L) {
            if (!archive.entries().isEmpty() || journal.l1EvaluationCount() != 0L
                    || journal.l2EvaluationCount() != 0L
                    || journal.productionPassCount() != 0L
                    || metadata.lastCompletedPassTick() != -1L
                    || (metadata.lastPassOutcome()
                            != CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome.NONE
                    && !preparedPassWasMutationFree)) {
                throw new IllegalArgumentException(
                        "Career zero-delta archive state contains producer mutations");
            }
        } else {
            boolean completedPrefix = journal.l1EvaluationCount() == delta
                    && journal.l2EvaluationCount() == delta
                    && journal.productionPassCount() == delta
                    && metadata.lastCompletedPassTick() == tick
                    && (metadata.lastPassOutcome()
                            == CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome.COMPLETED
                    || preparedPassWasMutationFree);
            if (!completedPrefix) {
                throw new IllegalArgumentException(
                        "Career post-install producer counts do not cover the captured ticks");
            }
        }

        return new TransitionArchiveEvidence(
                TransitionCompleteness.POST_INSTALL_PRODUCER_TRANSITIONS_COMPLETE,
                BaselineSource.TRUSTED_JOURNAL_INSTALL, baseline, tick, delta,
                journal.l1EvaluationCount(), journal.l2EvaluationCount(),
                journal.productionPassCount(), sourceHighWater, archiveHighWater,
                metadata.lastPassOutcome(), preparedPassWasMutationFree);
    }
}
