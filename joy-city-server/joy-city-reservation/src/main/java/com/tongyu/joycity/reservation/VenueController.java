package com.tongyu.joycity.reservation;

import com.tongyu.joycity.common.ApiResult;
import com.tongyu.joycity.framework.Sessions.Principal;
import com.tongyu.joycity.framework.Access;
import static com.tongyu.joycity.framework.Sessions.Scope.*;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import org.springframework.web.bind.annotation.*;
import static com.tongyu.joycity.common.ApiResult.success;
import static com.tongyu.joycity.reservation.VenueRules.Receipt;

@RestController
class VenueController {
    private final VenueQueries queries;
    private final BookingService bookings;
    private final VenueOperations operations;

    VenueController(VenueQueries queries, BookingService bookings, VenueOperations operations) {
        this.queries=queries;
        this.bookings=bookings;
        this.operations=operations;
    }

    @ModelAttribute
    void noCache(HttpServletResponse response) {
        response.setHeader("Cache-Control","no-store");
    }

    @Access(PUBLIC)
    @GetMapping("/venue/catalog")
    ApiResult<VenueQueries.Catalog> catalog(@RequestParam String city) {
        return success(queries.catalog(city));
    }

    @Access(PUBLIC)
    @GetMapping("/venue/schedule/{shop}")
    ApiResult<VenueQueries.Schedule> schedule(@PathVariable long shop,@RequestParam LocalDate day) {
        return success(queries.schedule(shop,day));
    }

    @GetMapping("/venue/mine")
    ApiResult<VenueQueries.Mine> mine(@RequestAttribute Principal principal) {
        return success(queries.mine(principal.userId()));
    }

    @GetMapping("/venue/ledger")
    ApiResult<java.util.List<VenueQueries.Entry>> ledger(@RequestAttribute Principal principal,
                                                       @RequestParam int year) {
        return success(queries.ledger(principal.userId(),year));
    }

    @PostMapping("/venue/notices/read")
    ApiResult<Boolean> readAll(@RequestAttribute Principal principal) {
        operations.readAll(principal.userId());
        return success(true);
    }

    @PostMapping("/messages/{id}/read")
    ApiResult<Boolean> read(@RequestAttribute Principal principal,@PathVariable long id) {
        operations.read(principal.userId(),id);
        return success(true);
    }

    @PostMapping("/slots/{id}/book")
    ApiResult<Receipt> book(@RequestAttribute Principal principal,@PathVariable long id,
                            @RequestHeader("Idempotency-Key") String key,
                            @RequestHeader(value="X-Expected-Price",required=false) Integer price) {
        return success(bookings.book(principal.userId(),id,key,price));
    }

    @PostMapping("/slots/{id}/wait")
    ApiResult<Receipt> waitForSlot(@RequestAttribute Principal principal,@PathVariable long id,
                                   @RequestHeader("Idempotency-Key") String key) {
        return success(bookings.join(principal.userId(),id,key));
    }

    @DeleteMapping("/waiting/{id}")
    ApiResult<Receipt> leave(@RequestAttribute Principal principal,@PathVariable long id,
                             @RequestHeader("Idempotency-Key") String key) {
        return success(bookings.leave(principal.userId(),id,key));
    }

    @PostMapping("/orders/{id}/pay")
    ApiResult<Receipt> pay(@RequestAttribute Principal principal,@PathVariable long id,
                           @RequestHeader("Idempotency-Key") String key) {
        return success(bookings.pay(principal.userId(),id,key));
    }

    @PostMapping("/orders/{id}/cancel")
    ApiResult<Receipt> cancel(@RequestAttribute Principal principal,@PathVariable long id,
                              @RequestHeader("Idempotency-Key") String key) {
        return success(bookings.release(principal.userId(),id,false,key));
    }

    @PostMapping("/orders/{id}/refund")
    ApiResult<Receipt> refund(@RequestAttribute Principal principal,@PathVariable long id,
                              @RequestHeader("Idempotency-Key") String key) {
        return success(bookings.release(principal.userId(),id,true,key));
    }

    @Access(MERCHANT)
    @GetMapping("/merchant/venues")
    ApiResult<?> managed(@RequestAttribute Principal principal) {
        return success(queries.managed(principal.userId()));
    }

    @Access(MERCHANT)
    @GetMapping("/merchant/venues/{shop}/report")
    ApiResult<VenueQueries.Report> report(@RequestAttribute Principal principal,@PathVariable long shop,
                                         @RequestParam LocalDate day) {
        return success(queries.report(principal.userId(),shop,day));
    }

    record Change(@NotNull Boolean open, Instant opens, Integer price) {}
    @Access(MERCHANT)
    @PatchMapping("/merchant/slots/{id}")
    ApiResult<Boolean> change(@RequestAttribute Principal principal,@PathVariable long id,
                              @Valid @RequestBody Change change) {
        operations.change(principal.userId(),id,change.open,change.opens,change.price);
        return success(true);
    }

    record Verification(@Positive long shopId, @NotBlank @Pattern(regexp="[a-fA-F0-9]{12}") String code) {}
    @Access(MERCHANT)
    @PostMapping("/merchant/verify")
    ApiResult<Receipt> verify(@RequestAttribute Principal principal,@Valid @RequestBody Verification input,
                              @RequestHeader("Idempotency-Key") String key) {
        return success(bookings.verify(principal.userId(),input.shopId,input.code,key));
    }
}
