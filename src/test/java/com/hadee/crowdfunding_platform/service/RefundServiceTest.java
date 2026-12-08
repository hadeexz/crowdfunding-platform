package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.hadee.crowdfunding_platform.exception.PaymentGatewayException;
import com.hadee.crowdfunding_platform.payment.PaymentGateway;

@ExtendWith(MockitoExtension.class)
class RefundServiceTest {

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
    void successful_refund_goes_through_all_three_steps() {
        when(stateService.prepare(1L)).thenReturn(request);
        when(paymentGateway.refund("pay_mock_1", new BigDecimal("90.00"), "refund_tx_1"))
                .thenReturn("rfnd_mock_1");
        when(stateService.complete(request, "rfnd_mock_1")).thenReturn(true);

        assertEquals(RefundService.Outcome.REFUNDED, service.refundPayment(1L));
    }

    @Test
    void payment_that_must_not_be_refunded_never_reaches_the_gateway() {
        when(stateService.prepare(1L)).thenReturn(null);

        assertEquals(RefundService.Outcome.NOT_REFUNDABLE, service.refundPayment(1L));
        verifyNoInteractions(paymentGateway);
    }

    @Test
    void gateway_failure_is_recorded_and_the_refund_stays_owed() {
        when(stateService.prepare(1L)).thenReturn(request);
        when(paymentGateway.refund(anyString(), any(BigDecimal.class), anyString()))
                .thenThrow(new PaymentGatewayException("gateway down"));

        assertEquals(RefundService.Outcome.GATEWAY_FAILED, service.refundPayment(1L));
        verify(stateService).recordFailure(1L, "gateway down");
        verify(stateService, never()).complete(any(), anyString());
    }

    @Test
    void the_same_payment_cannot_be_refunded_twice_at_the_same_time() {
        when(stateService.prepare(1L)).thenReturn(request);
        // While the gateway is "working", a second call for the same payment arrives
        when(paymentGateway.refund(anyString(), any(BigDecimal.class), anyString()))
                .thenAnswer(invocation -> {
                    assertEquals(RefundService.Outcome.ALREADY_IN_PROGRESS, service.refundPayment(1L));
                    return "rfnd_mock_1";
                });
        when(stateService.complete(request, "rfnd_mock_1")).thenReturn(true);

        assertEquals(RefundService.Outcome.REFUNDED, service.refundPayment(1L));
    }
}