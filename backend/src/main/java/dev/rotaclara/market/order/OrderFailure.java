package dev.rotaclara.market.order;

public final class OrderFailure extends RuntimeException {
    public enum Kind { INVALID, MISSING, CONFLICT }

    private final Kind kind;

    public OrderFailure(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
