package StockMainAction.application.formal;

import StockMainAction.model.core.ExecutionResult;
import StockMainAction.model.core.OrderSubmissionResult;
import StockMainAction.model.core.CareerTradeFailureMessages;
import StockMainAction.model.core.CommittedTradePublicationException;
import StockMainAction.model.game.CareerCloseResult;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.game.CareerSimulationSpeed;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.persistence.session.SessionPublishException;
import StockMainAction.application.research.PlayerEvidenceRole;
import StockMainAction.application.research.PlayerHypothesisId;
import StockMainAction.application.research.PlayerHypothesisStatus;
import StockMainAction.application.research.PlayerResearchDiscardToken;
import StockMainAction.application.research.PlayerResearchOrderEvidenceId;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Mutation boundary for the formal trading UI.  It accepts only detached
 * scalar inputs and routes every mutation through GameSessionRuntime or the
 * existing persistence service.
 */
public final class FormalTradingCommandGateway {
    private final GameSessionRuntime runtime;
    private final GameSessionPersistenceService persistence;
    private final Consumer<PreviewAction> previewRecorder;
    private final boolean inMemoryCareer;

    public FormalTradingCommandGateway(GameSessionRuntime runtime,
            GameSessionPersistenceService persistence) {
        this(runtime, persistence, null);
    }

    private FormalTradingCommandGateway(GameSessionRuntime runtime,
            GameSessionPersistenceService persistence,
            Consumer<PreviewAction> previewRecorder) {
        this(runtime, persistence, previewRecorder, false);
    }

    private FormalTradingCommandGateway(GameSessionRuntime runtime,
            GameSessionPersistenceService persistence,
            Consumer<PreviewAction> previewRecorder, boolean inMemoryCareer) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.previewRecorder = previewRecorder;
        this.inMemoryCareer = inMemoryCareer;
        if (inMemoryCareer) {
            if (previewRecorder != null || persistence != null
                    || !runtime.isCurrentSessionCareerInformationRestricted()) {
                throw new IllegalArgumentException(
                        "in-memory Career gateway requires a live Career root and no repository");
            }
            this.persistence = null;
        } else {
            this.persistence = previewRecorder == null
                    ? Objects.requireNonNull(persistence, "persistence") : persistence;
        }
    }

    /**
     * Creates a preview-only gateway.  Commands are recorded for UI evidence
     * and never reach matching, account mutation, or persistence.
     */
    public static FormalTradingCommandGateway preview(GameSessionRuntime runtime,
            Consumer<PreviewAction> previewRecorder) {
        return new FormalTradingCommandGateway(runtime, null,
                Objects.requireNonNull(previewRecorder, "previewRecorder"));
    }

    /** Creates a Career gameplay gateway with save/load deliberately unavailable. */
    public static FormalTradingCommandGateway inMemoryCareer(GameSessionRuntime runtime) {
        return new FormalTradingCommandGateway(runtime, null, null, true);
    }

    /** Detached command evidence emitted by the preview gateway. */
    public record PreviewAction(
            String command,
            SessionGeneration generation,
            int quantity,
            double price,
            String orderId,
            String saveId) {
        public PreviewAction {
            command = Objects.requireNonNull(command, "command").strip();
            if (command.isEmpty() || generation == null || quantity < 0
                    || !Double.isFinite(price) || price < 0) {
                throw new IllegalArgumentException("invalid preview action");
            }
            orderId = orderId == null ? "" : orderId.strip();
            saveId = saveId == null ? "" : saveId.strip();
        }
    }

    public FormalCommandResult<ExecutionResult> marketBuy(
            SessionGeneration generation, int quantity) {
        FormalCommandResult<ExecutionResult> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        if (quantity <= 0) return rejected(generation, "股數必須大於 0");
        if (previewRecorder != null) {
            return preview(generation, new PreviewAction(
                    "MARKET_BUY", generation, quantity, 0.0, null, null));
        }
        return executeTrade(generation, () -> runtime.executeMarketBuyResult(generation, quantity),
                FormalTradingCommandGateway::classifyExecution);
    }

    public FormalCommandResult<ExecutionResult> marketSell(
            SessionGeneration generation, int quantity) {
        FormalCommandResult<ExecutionResult> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        if (quantity <= 0) return rejected(generation, "股數必須大於 0");
        if (previewRecorder != null) {
            return preview(generation, new PreviewAction(
                    "MARKET_SELL", generation, quantity, 0.0, null, null));
        }
        return executeTrade(generation, () -> runtime.executeMarketSellResult(generation, quantity),
                FormalTradingCommandGateway::classifyExecution);
    }

    public FormalCommandResult<OrderSubmissionResult> limitBuy(
            SessionGeneration generation, int quantity, double price) {
        FormalCommandResult<OrderSubmissionResult> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        if (quantity <= 0 || !validPrice(price)) return rejected(generation, "股數與價格必須有效");
        if (previewRecorder != null) {
            return preview(generation, new PreviewAction(
                    "LIMIT_BUY", generation, quantity, price, null, null));
        }
        return executeTrade(generation,
                () -> runtime.executeLimitBuyResult(generation, quantity, price),
                result -> result.accepted() ? FormalCommandStatus.ACCEPTED : FormalCommandStatus.REJECTED);
    }

    public FormalCommandResult<OrderSubmissionResult> limitSell(
            SessionGeneration generation, int quantity, double price) {
        FormalCommandResult<OrderSubmissionResult> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        if (quantity <= 0 || !validPrice(price)) return rejected(generation, "股數與價格必須有效");
        if (previewRecorder != null) {
            return preview(generation, new PreviewAction(
                    "LIMIT_SELL", generation, quantity, price, null, null));
        }
        return executeTrade(generation,
                () -> runtime.executeLimitSellResult(generation, quantity, price),
                result -> result.accepted() ? FormalCommandStatus.ACCEPTED : FormalCommandStatus.REJECTED);
    }

    public FormalCommandResult<Boolean> cancel(
            SessionGeneration generation, String orderId) {
        FormalCommandResult<Boolean> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        if (orderId == null || orderId.isBlank()) return rejected(generation, "訂單編號不可為空");
        if (previewRecorder != null) {
            return preview(generation, new PreviewAction(
                    "CANCEL", generation, 0, 0.0, orderId, null));
        }
        return executeTrade(generation, () -> runtime.cancelPersonalOrder(generation, orderId),
                cancelled -> cancelled ? FormalCommandStatus.CANCELLED : FormalCommandStatus.REJECTED);
    }

    /** Opens the expected Career day; the root-owned scheduler remains the tick owner. */
    public FormalCommandResult<Boolean> openCareerMarket(
            SessionGeneration generation, int expectedDay) {
        FormalCommandResult<Boolean> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        if (previewRecorder != null || !runtime.isCurrentSessionCareerInformationRestricted()) {
            return rejected(generation, "Career 日循環命令僅適用於正式 Career 場次");
        }
        if (expectedDay < 1) return rejected(generation, "交易日必須大於 0");
        return execute(generation, () -> runtime.openCareerMarket(generation, expectedDay),
                ignored -> FormalCommandStatus.ACCEPTED, true);
    }

    /** Closes the expected Career day and preserves typed retry/in-doubt outcomes. */
    public FormalCommandResult<CareerCloseResult> closeCareerTradingDay(
            SessionGeneration generation, int expectedDay) {
        FormalCommandResult<CareerCloseResult> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        if (previewRecorder != null || !runtime.isCurrentSessionCareerInformationRestricted()) {
            return rejected(generation, "Career 日循環命令僅適用於正式 Career 場次");
        }
        if (expectedDay < 1) return rejected(generation, "交易日必須大於 0");
        return execute(generation,
                () -> runtime.closeCareerTradingDay(generation, expectedDay),
                result -> switch (result.status()) {
                    case COMPLETED -> FormalCommandStatus.ACCEPTED;
                    case RETRY_REQUIRED -> FormalCommandStatus.REJECTED;
                    case RECONCILIATION_FAILED, IN_DOUBT -> FormalCommandStatus.FAILED;
                }, true);
    }

    /** Ends the expected Career only after a confirmed close and below-threshold valuation. */
    public FormalCommandResult<CareerCollapseOutcome> endCareerAfterClose(
            SessionGeneration generation, int expectedDay) {
        FormalCommandResult<CareerCollapseOutcome> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        if (previewRecorder != null || !runtime.isCurrentSessionCareerInformationRestricted()) {
            return rejected(generation, "Career 結束命令僅適用於正式 Career 場次");
        }
        if (expectedDay < 1) return rejected(generation, "交易日必須大於 0");
        return execute(generation, () -> runtime.endCareerAfterClose(generation, expectedDay),
                outcome -> outcome.status() == CareerCollapseOutcome.Status.COLLAPSED
                        ? FormalCommandStatus.ACCEPTED : FormalCommandStatus.REJECTED,
                true);
    }

    /** Advances only a completed close to the next Career PRE_MARKET day. */
    public FormalCommandResult<CareerTradingDaySnapshot> advanceCareerDay(
            SessionGeneration generation, int closedDay) {
        FormalCommandResult<CareerTradingDaySnapshot> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        if (previewRecorder != null || !runtime.isCurrentSessionCareerInformationRestricted()) {
            return rejected(generation, "Career 日循環命令僅適用於正式 Career 場次");
        }
        if (closedDay < 1) return rejected(generation, "交易日必須大於 0");
        return execute(generation,
                () -> runtime.advanceCareerDay(generation, closedDay),
                state -> state.day() == (long) closedDay + 1L
                        && state.phase() == CareerTradingPhase.PRE_MARKET
                        && !state.tradingFrozen()
                        ? FormalCommandStatus.ACCEPTED : FormalCommandStatus.FAILED,
                true);
    }

    /** Changes the existing root-owned Career scheduler speed. */
    public FormalCommandResult<CareerSimulationSpeed> setCareerSimulationSpeed(
            SessionGeneration generation, CareerSimulationSpeed speed) {
        FormalCommandResult<CareerSimulationSpeed> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        if (previewRecorder != null || !runtime.isCurrentSessionCareerInformationRestricted()) {
            return rejected(generation, "Career 速度命令僅適用於正式 Career 場次");
        }
        if (speed == null) return rejected(generation, "模擬速度不可為空");
        return execute(generation, () -> {
            runtime.setCareerSimulationSpeed(generation, speed);
            return speed;
        }, ignored -> FormalCommandStatus.ACCEPTED, true);
    }

    public FormalCommandResult<GameSessionPersistenceService.SaveResult> save(
            SessionGeneration generation, String saveId) {
        return save(generation, saveId, null);
    }

    /**
     * Saves through the same generation-bound persistence route while carrying
     * optional player-facing display metadata in the save envelope.
     */
    public FormalCommandResult<GameSessionPersistenceService.SaveResult> save(
            SessionGeneration generation, String saveId, String displayName) {
        FormalCommandResult<GameSessionPersistenceService.SaveResult> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        if (inMemoryCareer) {
            return rejected(generation, "Career 存檔功能尚未開放；關閉場次會失去進度");
        }
        SaveId id;
        try {
            id = SaveId.of(saveId);
        } catch (RuntimeException exception) {
            return rejected(generation, exception.getMessage());
        }
        if (previewRecorder != null) {
            return preview(generation, new PreviewAction(
                    "SAVE", generation, 0, 0.0, null, saveId));
        }
        return execute(generation, () -> persistence.save(id, displayName, generation),
                ignored -> FormalCommandStatus.SAVED);
    }

    public FormalCommandResult<GameSessionPersistenceService.LoadResult> load(
            SessionGeneration generation, String saveId) {
        if (inMemoryCareer) {
            FormalCommandResult<GameSessionPersistenceService.LoadResult> stale = staleIfNeeded(generation);
            if (stale != null) return stale;
            return rejected(generation, "Career 讀檔功能尚未開放");
        }
        if (previewRecorder != null) return load(generation, saveId, (PlayerResearchDiscardToken) null);
        PlayerResearchDiscardToken token = runtime.researchDiscardToken();
        if (token.hasResearch()) {
            return rejected(generation, "載入會清除目前場次研究，請先完成載入確認");
        }
        return load(generation, saveId, token);
    }

    /** Load with the research revision captured before discard confirmation. */
    public FormalCommandResult<GameSessionPersistenceService.LoadResult> load(
            SessionGeneration generation, String saveId, PlayerResearchDiscardToken discardToken) {
        FormalCommandResult<GameSessionPersistenceService.LoadResult> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        if (inMemoryCareer) return rejected(generation, "Career 讀檔功能尚未開放");
        if (discardToken == null && previewRecorder == null) {
            PlayerResearchDiscardToken currentToken = runtime.researchDiscardToken();
            if (currentToken.hasResearch()) {
                return rejected(generation, "載入會清除目前場次研究，請先完成載入確認");
            }
            discardToken = currentToken;
        }
        if (discardToken != null && discardToken.generation() != generation.value()) {
            return rejected(generation, "研究所屬場次已變更，請重新整理後再載入");
        }
        SaveId id;
        try {
            id = SaveId.of(saveId);
        } catch (RuntimeException exception) {
            return rejected(generation, exception.getMessage());
        }
        if (previewRecorder != null) {
            return preview(generation, new PreviewAction(
                    "LOAD", generation, 0, 0.0, null, saveId));
        }
        long approvedRevision = discardToken == null ? -1L : discardToken.revision();
        return execute(generation,
                () -> persistence.loadAndPublish(id, generation, approvedRevision),
                ignored -> FormalCommandStatus.LOADED);
    }

    public FormalCommandResult<PlayerHypothesisId> createHypothesis(
            SessionGeneration generation, String target, String thesis, String notes) {
        if (previewRecorder != null) return researchUnavailableInPreview(generation);
        FormalCommandResult<PlayerHypothesisId> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        return execute(generation, () -> runtime.createPlayerHypothesis(
                generation, target, thesis, notes), ignored -> FormalCommandStatus.ACCEPTED);
    }

    public FormalCommandResult<Void> updateHypothesis(SessionGeneration generation,
            PlayerHypothesisId id, String target, String thesis, String notes, int confidence,
            PlayerHypothesisStatus status, String invalidationReason) {
        if (previewRecorder != null) return researchUnavailableInPreview(generation);
        FormalCommandResult<Void> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        return execute(generation, () -> {
            runtime.updatePlayerHypothesis(generation, id, target, thesis, notes,
                    confidence, status, invalidationReason);
            return null;
        }, ignored -> FormalCommandStatus.ACCEPTED);
    }

    public FormalCommandResult<Void> deleteHypothesis(
            SessionGeneration generation, PlayerHypothesisId id) {
        if (previewRecorder != null) return researchUnavailableInPreview(generation);
        FormalCommandResult<Void> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        return execute(generation, () -> {
            runtime.deletePlayerHypothesis(generation, id);
            return null;
        }, ignored -> FormalCommandStatus.ACCEPTED);
    }

    public FormalCommandResult<Void> attachEvidence(SessionGeneration generation,
            PlayerHypothesisId id, long sourceGeneration, long sourceSequence,
            PlayerEvidenceRole role, String note) {
        if (previewRecorder != null) return researchUnavailableInPreview(generation);
        FormalCommandResult<Void> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        return execute(generation, () -> {
            runtime.attachPlayerResearchEvidence(generation, id, sourceGeneration,
                    sourceSequence, role, note);
            return null;
        }, ignored -> FormalCommandStatus.ACCEPTED);
    }

    public FormalCommandResult<Void> attachCareerArchivedEvidence(SessionGeneration generation,
            PlayerHypothesisId id,
            CareerPublicIntelligenceOwnerSnapshot.ArchivedTransitionIdentity sourceIdentity,
            PlayerEvidenceRole role, String note) {
        if (previewRecorder != null) return researchUnavailableInPreview(generation);
        FormalCommandResult<Void> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        return execute(generation, () -> {
            runtime.attachCareerArchivedResearchEvidence(generation, id, sourceIdentity,
                    role, note);
            return null;
        }, ignored -> FormalCommandStatus.ACCEPTED);
    }

    public FormalCommandResult<Void> removeEvidence(SessionGeneration generation,
            PlayerHypothesisId id, long sourceGeneration, long sourceSequence) {
        if (previewRecorder != null) return researchUnavailableInPreview(generation);
        FormalCommandResult<Void> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        return execute(generation, () -> {
            runtime.removePlayerResearchEvidence(generation, id, sourceGeneration, sourceSequence);
            return null;
        }, ignored -> FormalCommandStatus.ACCEPTED);
    }

    public FormalCommandResult<Void> attachPlayerTradeEvidence(SessionGeneration generation,
            PlayerHypothesisId id, long sourceGeneration, String transactionId,
            PlayerEvidenceRole role, String note) {
        if (previewRecorder != null) return researchUnavailableInPreview(generation);
        FormalCommandResult<Void> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        return execute(generation, () -> {
            runtime.attachPlayerTradeResearchEvidence(generation, id, sourceGeneration,
                    transactionId, role, note);
            return null;
        }, ignored -> FormalCommandStatus.ACCEPTED);
    }

    public FormalCommandResult<Void> attachCareerPlayerTradeHistoryEvidence(
            SessionGeneration generation, PlayerHypothesisId id,
            GameSessionRuntime.CareerPlayerTradeHistoryPage.RowIdentity rowIdentity,
            PlayerEvidenceRole role, String note) {
        if (previewRecorder != null) return researchUnavailableInPreview(generation);
        if (!inMemoryCareer) {
            return rejected(generation, "Career 歷史成交附件僅限可信 Career 場次");
        }
        FormalCommandResult<Void> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        return execute(generation, () -> {
            runtime.attachCareerPlayerTradeHistoryResearchEvidence(generation, id,
                    rowIdentity, role, note);
            return null;
        }, ignored -> FormalCommandStatus.ACCEPTED, true);
    }

    public FormalCommandResult<Void> attachCareerPlayerLimitCancellationEvidence(
            SessionGeneration generation, PlayerHypothesisId id,
            GameSessionRuntime.CareerPlayerLimitCancellationEvidencePage.RowIdentity rowIdentity,
            PlayerEvidenceRole role, String note) {
        if (previewRecorder != null) return researchUnavailableInPreview(generation);
        if (!inMemoryCareer) {
            return rejected(generation, "Career 撤單研究附件僅限可信 Career 場次");
        }
        FormalCommandResult<Void> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        return execute(generation, () -> {
            runtime.attachCareerPlayerLimitCancellationResearchEvidence(
                    generation, id, rowIdentity, role, note);
            return null;
        }, ignored -> FormalCommandStatus.ACCEPTED, true);
    }

    public FormalCommandResult<Void> removePlayerTradeEvidence(SessionGeneration generation,
            PlayerHypothesisId id, long sourceGeneration, String transactionId) {
        if (previewRecorder != null) return researchUnavailableInPreview(generation);
        FormalCommandResult<Void> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        return execute(generation, () -> {
            runtime.removePlayerTradeResearchEvidence(generation, id, sourceGeneration,
                    transactionId);
            return null;
        }, ignored -> FormalCommandStatus.ACCEPTED);
    }

    public FormalCommandResult<Void> removePlayerOrderEvidence(SessionGeneration generation,
            PlayerHypothesisId id, PlayerResearchOrderEvidenceId evidenceId) {
        if (previewRecorder != null) return researchUnavailableInPreview(generation);
        if (!inMemoryCareer) {
            return rejected(generation, "Career 撤單研究附件僅限可信 Career 場次");
        }
        FormalCommandResult<Void> stale = staleIfNeeded(generation);
        if (stale != null) return stale;
        return execute(generation, () -> {
            runtime.removePlayerOrderResearchEvidence(generation, id, evidenceId);
            return null;
        }, ignored -> FormalCommandStatus.ACCEPTED, true);
    }

    private <T> FormalCommandResult<T> preview(SessionGeneration generation, PreviewAction action) {
        try {
            previewRecorder.accept(action);
            return new FormalCommandResult<>(previewStatus(action.command()), generation,
                    null, "Preview only：已記錄 " + action.command() + "，不會執行正式操作");
        } catch (RuntimeException exception) {
            return failed(generation, exception.getMessage());
        }
    }

    private static FormalCommandStatus previewStatus(String command) {
        return switch (command) {
            case "SAVE" -> FormalCommandStatus.SAVED;
            case "LOAD" -> FormalCommandStatus.LOADED;
            case "CANCEL" -> FormalCommandStatus.CANCELLED;
            default -> FormalCommandStatus.ACCEPTED;
        };
    }

    private <T> FormalCommandResult<T> executeTrade(SessionGeneration generation,
            CheckedSupplier<T> action, StatusMapper<T> mapper) {
        boolean career = runtime.isCurrentSessionCareerInformationRestricted();
        return execute(generation, action, value -> {
            if (!career) return mapper.status(value);
            if (value instanceof ExecutionResult execution) {
                return classifyExecution(execution, true);
            }
            if (value instanceof OrderSubmissionResult submission && !submission.accepted()
                    && CareerTradeFailureMessages.isInternalFailure(submission.failureReason())) {
                return FormalCommandStatus.FAILED;
            }
            if (value instanceof Boolean cancelled && !cancelled) {
                return FormalCommandStatus.FAILED;
            }
            return mapper.status(value);
        }, career);
    }

    private <T> FormalCommandResult<T> execute(SessionGeneration generation,
            CheckedSupplier<T> action, StatusMapper<T> mapper) {
        return execute(generation, action, mapper, false);
    }

    private <T> FormalCommandResult<T> execute(SessionGeneration generation,
            CheckedSupplier<T> action, StatusMapper<T> mapper, boolean safeCareerErrors) {
        if (generation == null) {
            return new FormalCommandResult<>(FormalCommandStatus.REJECTED,
                    runtime.currentGeneration(), null, "缺少 session generation");
        }
        try {
            T value = action.get();
            FormalCommandStatus status = mapper.status(value);
            return new FormalCommandResult<>(status, runtime.currentGeneration(),
                    value, statusMessage(status, value, safeCareerErrors));
        } catch (SessionPublishException exception) {
            if (exception.code() == SessionPublishException.Code.STALE_SESSION_GENERATION) {
                return stale(generation);
            }
            if (exception.code() == SessionPublishException.Code.STALE_RESEARCH_REVISION) {
                return rejected(generation, exception.getMessage());
            }
            if (exception.code() == SessionPublishException.Code.POST_COMMIT_CLEANUP_FAILED) {
                FormalCommandStatus committedStatus = mapper.status(null);
                return new FormalCommandResult<>(committedStatus, runtime.currentGeneration(), null,
                        "新場次已提交，玩家研究已清除；舊場次清理失敗，請確認目前遊戲畫面");
            }
            return failed(generation, safeCareerErrors
                    ? CareerTradeFailureMessages.INTERNAL_FAILURE : exception.getMessage());
        } catch (CommittedTradePublicationException exception) {
            return failed(generation, safeCareerErrors
                    ? CareerTradeFailureMessages.forCommittedFailure(exception.failureKind())
                    : exception.getMessage());
        } catch (GameSessionRuntime.CareerTradeResearchAttachmentRejectedException exception) {
            return rejected(generation, exception.safeMessage());
        } catch (GameSessionRuntime.CareerOrderResearchAttachmentRejectedException exception) {
            return rejected(generation, exception.safeMessage());
        } catch (IllegalArgumentException exception) {
            return safeCareerErrors
                    ? failed(generation, CareerTradeFailureMessages.INTERNAL_FAILURE)
                    : rejected(generation, exception.getMessage());
        } catch (RuntimeException exception) {
            return failed(generation, safeCareerErrors
                    ? CareerTradeFailureMessages.INTERNAL_FAILURE : exception.getMessage());
        }
    }

    private static FormalCommandStatus classifyExecution(ExecutionResult result) {
        return classifyExecution(result, false);
    }

    private static FormalCommandStatus classifyExecution(ExecutionResult result, boolean career) {
        if (result.isFilled()) return FormalCommandStatus.FILLED;
        if (result.isPartiallyFilled()) return FormalCommandStatus.PARTIALLY_FILLED;
        if (career && CareerTradeFailureMessages.isInternalFailure(result.failureReason())) {
            return FormalCommandStatus.FAILED;
        }
        return FormalCommandStatus.REJECTED;
    }

    private static String statusMessage(FormalCommandStatus status, Object value,
            boolean safeCareerErrors) {
        if (value instanceof CareerSimulationSpeed speed) {
            return switch (speed) {
                case PAUSED -> "模擬已暫停";
                case NORMAL -> "模擬速度已設為 1x";
                case FAST -> "模擬速度已設為 2x";
                case TURBO -> "模擬速度已設為 4x";
            };
        }
        if (value instanceof CareerCloseResult close) {
            return switch (close.status()) {
                case COMPLETED -> "本交易日已收盤";
                case RETRY_REQUIRED -> "收盤尚未完成，請重新確認交易日狀態後再試";
                case RECONCILIATION_FAILED -> "收盤核對未完成，交易已暫停";
                case IN_DOUBT -> "收盤結果不明，請勿重送並先確認目前狀態";
            };
        }
        if (value instanceof CareerCollapseOutcome collapse) {
            return collapse.status() == CareerCollapseOutcome.Status.COLLAPSED
                    ? "Career 已結束；舊場次結算與研究仍可查詢"
                    : "目前淨資產未低於 Career 結束門檻";
        }
        if (value instanceof CareerTradingDaySnapshot day) {
            return status == FormalCommandStatus.ACCEPTED
                    ? "已進入第 " + day.day() + " 日盤前"
                    : "隔日推進未完成，請重新讀取交易日狀態";
        }
        if (value instanceof ExecutionResult execution && execution.failureReason() != null) {
            return execution.failureReason();
        }
        if (value instanceof OrderSubmissionResult submission && submission.failureReason() != null) {
            return submission.failureReason();
        }
        if (value instanceof Boolean cancelled && !cancelled) {
            return safeCareerErrors ? CareerTradeFailureMessages.CANCELLATION_RESULT_UNKNOWN
                    : "找不到可取消的委託";
        }
        return status.name();
    }

    private <T> FormalCommandResult<T> stale(SessionGeneration requested) {
        return new FormalCommandResult<>(FormalCommandStatus.STALE_SESSION,
                runtime.currentGeneration(), null,
                "畫面所屬 session 已變更，請重新整理後再送出");
    }

    private <T> FormalCommandResult<T> staleIfNeeded(SessionGeneration requested) {
        if (requested == null || !requested.equals(runtime.currentGeneration())) {
            return stale(requested);
        }
        return null;
    }

    private <T> FormalCommandResult<T> failed(SessionGeneration requested, String message) {
        return new FormalCommandResult<>(FormalCommandStatus.FAILED,
                runtime.currentGeneration(), null, message == null ? "命令執行失敗" : message);
    }

    private <T> FormalCommandResult<T> rejected(SessionGeneration requested, String message) {
        SessionGeneration generation = requested == null ? runtime.currentGeneration() : requested;
        return new FormalCommandResult<>(FormalCommandStatus.REJECTED, generation, null,
                message == null ? "命令輸入無效" : message);
    }

    private <T> FormalCommandResult<T> researchUnavailableInPreview(SessionGeneration generation) {
        return rejected(generation, "預覽模式不會保存玩家研究，請在正式交易桌面操作");
    }

    private static boolean validPrice(double price) {
        return Double.isFinite(price) && price > 0;
    }

    @FunctionalInterface
    private interface CheckedSupplier<T> { T get(); }

    @FunctionalInterface
    private interface StatusMapper<T> { FormalCommandStatus status(T value); }
}
