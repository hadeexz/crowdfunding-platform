package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.hadee.crowdfunding_platform.exception.PaymentGatewayException;
import com.hadee.crowdfunding_platform.payment.PaymentGateway;

@ExtendWith(MockitoExtension.class)
class RefundServiceEdgeCaseTest {

    @Mock
    private RefundStateService stateService;
    @Mock
    private PaymentGateway paymentGateway;

    @InjectMocks
    private RefundService service;

    private final RefundStateService.RefundRequest request =
            new RefundStateService.RefundRequest(1L, 10L, "pay_mock_1",
                    new BigDecimal("90.00"), "refund_tx_1");

    @Test
    void money_sent_but_payment_no_longer_waiting_is_reported_as_not_refundable() {
        when(stateService.prepare(1L)).thenReturn(request);
        when(paymentGateway.refund(anyString(), any(BigDecimal.class), anyString()))
                .thenReturn("rfnd_mock_1");
        when(stateService.complete(request, "rfnd_mock_1")).thenReturn(false);

        assertEquals(RefundService.Outcome.NOT_REFUNDABLE, service.refundPayment(1L));
    }

    @Test
    void failure_while_saving_after_the_money_was_sent_is_not_hidden() {
        when(stateService.prepare(1L)).thenReturn(request);
        when(paymentGateway.refund(anyString(), any(BigDecimal.class), anyString()))
                .thenReturn("rfnd_mock_1");
        when(stateService.complete(request, "rfnd_mock_1"))
                .thenThrow(new IllegalStateException("database down"));

        assertThrows(IllegalStateException.class, () -> service.refundPayment(1L));
    }

    @Test
    void after_a_gateway_failure_the_same_payment_can_be_tried_again() {
        when(stateService.prepare(1L)).thenReturn(request);
        when(paymentGateway.refund(anyString(), any(BigDecimal.class), anyString()))
                .thenThrow(new PaymentGatewayException("gateway down"))
                .thenReturn("rfnd_mock_1");
        when(stateService.complete(request, "rfnd_mock_1")).thenReturn(true);

        assertEquals(RefundService.Outcome.GATEWAY_FAILED, service.refundPayment(1L));
        // the "in progress" lock must have been released, or this would be ALREADY_IN_PROGRESS
        assertEquals(RefundService.Outcome.REFUNDED, service.refundPayment(1L));
    }

    @Test
    void after_an_unexpected_error_the_lock_is_released_too() {
        when(stateService.prepare(1L))
                .thenThrow(new IllegalStateException("database down"))
                .thenReturn(null);

        assertThrows(IllegalStateException.class, () -> service.refundPayment(1L));
        assertEquals(RefundService.Outcome.NOT_REFUNDABLE, service.refundPayment(1L));
    }

    // A real two-thread test: thread 1 is "inside the gateway" while thread 2 asks again.
    @Test
    void second_thread_asking_for_the_same_refund_is_turned_away() throws Exception {
        CountDownLatch gatewayStarted = new CountDownLatch(1);
        CountDownLatch letGatewayFinish = new CountDownLatch(1);

        when(stateService.prepare(1L)).thenReturn(request);
        when(paymentGateway.refund(anyString(), any(BigDecimal.class), anyString()))
                .thenAnswer(invocation -> {
                    gatewayStarted.countDown();
                    letGatewayFinish.await(5, TimeUnit.SECONDS);
                    return "rfnd_mock_1";
                });
        when(stateService.complete(request, "rfnd_mock_1")).thenReturn(true);

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<RefundService.Outcome> first = pool.submit(() -> service.refundPayment(1L));

            assertTrue(gatewayStarted.await(5, TimeUnit.SECONDS));
            // thread 1 is busy with the gateway right now
            assertEquals(RefundService.Outcome.ALREADY_IN_PROGRESS, service.refundPayment(1L));

            letGatewayFinish.countDown();
            assertEquals(RefundService.Outcome.REFUNDED, first.get(5, TimeUnit.SECONDS));

            // the gateway was called exactly once: the donor was refunded once
            verify(paymentGateway, times(1))
                    .refund(anyString(), any(BigDecimal.class), anyString());
        } finally {
            pool.shutdownNow();
        }
    }
}