package dev.rotaclara.market.http;

import dev.rotaclara.market.order.CheckoutService;
import dev.rotaclara.market.order.OrderFailure;
import dev.rotaclara.market.order.OrderModels.Item;
import dev.rotaclara.market.order.OrderModels.Receipt;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final CheckoutService checkout;

    public OrderController(CheckoutService checkout) {
        this.checkout = checkout;
    }

    public record CheckoutRequest(@NotEmpty @Size(max = 20) List<@NotNull @Valid Item> items) {}

    @PostMapping
    public ResponseEntity<Receipt> create(@RequestHeader("Idempotency-Key") UUID key,
                                          @Valid @RequestBody CheckoutRequest request) {
        var outcome = checkout.place(key, request.items());
        if (outcome.replayed()) {
            return ResponseEntity.ok(outcome.receipt());
        }
        return ResponseEntity.created(URI.create("/api/orders/" + outcome.receipt().id())).body(outcome.receipt());
    }

    @GetMapping("/{id}")
    public Receipt receipt(@PathVariable UUID id) {
        return checkout.receipt(id);
    }

    @ExceptionHandler(OrderFailure.class)
    public ProblemDetail orderFailure(OrderFailure error) {
        var status = switch (error.kind()) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case MISSING -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
        };
        return ProblemDetail.forStatusAndDetail(status, error.getMessage());
    }
}
