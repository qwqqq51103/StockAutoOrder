package StockMainAction.model;

import java.util.Objects;

/** Two owner DTOs copied and reconciled while one account-exclusive capture cut is held. */
public final class CareerOrderBookAccountCaptureCut {
    private final CareerParticipantAccountOwnerSnapshot accounts;
    private final CareerOrderBookOwnerSnapshot orderBook;

    CareerOrderBookAccountCaptureCut(CareerParticipantAccountOwnerSnapshot accounts,
            CareerOrderBookOwnerSnapshot orderBook) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.orderBook = Objects.requireNonNull(orderBook, "orderBook");
        if (!accounts.careerId().equals(orderBook.careerId())
                || accounts.generation() != orderBook.generation()
                || accounts.day() != orderBook.day() || accounts.phase() != orderBook.phase()
                || accounts.tradingTicksCompleted() != orderBook.tradingTicksCompleted()
                || accounts.phaseEpoch() != orderBook.phaseEpoch()
                || accounts.simulationTick() != orderBook.simulationTick()) {
            throw new IllegalArgumentException("Career owner capture cut stamps differ");
        }
    }

    public CareerParticipantAccountOwnerSnapshot accounts() { return accounts; }
    public CareerOrderBookOwnerSnapshot orderBook() { return orderBook; }
}
