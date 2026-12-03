package org.bank.bms.loan.controller;

import org.bank.bms.loan.dto.*;
import org.bank.bms.loan.entity.LoanType;
import org.bank.bms.loan.service.LoanService;
import org.bank.bms.transaction.service.TransactionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.Jwt;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.bank.bms.loan.entity.LoanStatus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanControllerTest {
    @Mock LoanService loanService;
    @Mock TransactionService transactionService;
    LoanController controller;
    Jwt jwt;
    MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        controller = new LoanController(loanService, transactionService);
        jwt = Jwt.withTokenValue("test-token").header("alg", "none")
                .subject("customer-subject").build();
        request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
    }

    @Test
    void applyForLoan_shouldDelegateSubjectRequestAndClientIp() {
        ApplyLoanRequestDto dto = new ApplyLoanRequestDto(LoanType.PERSONAL,
                UUID.randomUUID(), new BigDecimal("25000.00"), 12, "Education");
        when(loanService.applyForLoan(eq("customer-subject"), same(dto), eq("127.0.0.1")))
                .thenReturn(null);
        assertNull(controller.applyForLoan(jwt, dto, request));
        verify(loanService).applyForLoan("customer-subject", dto, "127.0.0.1");
    }

    @Test
    void getStaffLoanApplications_shouldDelegateFiltersAndPagination() {
        Page<LoanStaffApplicationSummaryDto> page = new PageImpl<>(
                List.of(), PageRequest.of(0, 10), 0
        );
        when(loanService.getStaffLoanApplications(LoanStatus.APPROVED, "smith", 0, 10))
                .thenReturn(page);

        assertSame(page, controller.getStaffLoanApplications(
                LoanStatus.APPROVED, "smith", 0, 10
        ));
        verify(loanService).getStaffLoanApplications(LoanStatus.APPROVED, "smith", 0, 10);
    }

    @Test
    void getStaffLoanApplication_shouldPassStaffSubjectAndClientIp() {
        UUID loanId = UUID.randomUUID();
        controller.getStaffLoanApplication(loanId, jwt, request);
        verify(loanService).getStaffLoanApplication(loanId, "customer-subject", "127.0.0.1");
    }

    @Test
    void getMyLoans_shouldUseAuthenticatedSubject() {
        when(loanService.getMyLoans("customer-subject")).thenReturn(List.of());
        assertTrue(controller.getMyLoans(jwt).isEmpty());
        verify(loanService).getMyLoans("customer-subject");
    }

    @Test
    void startLoanReview_shouldDelegateStaffSubjectAndClientIp() {
        UUID loanId = UUID.randomUUID();
        controller.startLoanReview(loanId, jwt, request);
        verify(loanService).startLoanReview(loanId, "customer-subject", "127.0.0.1");
    }

    @Test
    void reviewLoan_shouldDelegateLoanIdStaffSubjectAndIp() {
        UUID loanId = UUID.randomUUID();
        LoanReviewRequestDto dto = new LoanReviewRequestDto(false, null, null, "Reason");
        controller.reviewLoan(loanId, jwt, dto, request);
        verify(loanService).reviewLoan(loanId, dto, "customer-subject", "127.0.0.1");
    }

    @Test
    void disburseLoan_shouldDelegateLoanIdSubjectAndIp() {
        UUID loanId = UUID.randomUUID();
        controller.disburseLoan(loanId, jwt, request);
        verify(loanService).disburseLoan(loanId, "customer-subject", "127.0.0.1");
    }

    @Test
    void repayLoan_shouldDelegateIdempotencyKeyAndIp() {
        LoanRepaymentRequestDto dto = new LoanRepaymentRequestDto(
                UUID.randomUUID(), UUID.randomUUID(), null, "123456");
        controller.repayLoan(jwt, dto, "idem-123", request);
        verify(transactionService).repayLoan("customer-subject", dto, "idem-123", "127.0.0.1");
    }

    @Test
    void getLoanRepayments_shouldDelegateCustomerAndLoanIds() {
        UUID loanId = UUID.randomUUID();
        when(loanService.getLoanRepayments("customer-subject", loanId)).thenReturn(List.of());
        assertTrue(controller.getLoanRepayments(loanId, jwt).isEmpty());
        verify(loanService).getLoanRepayments("customer-subject", loanId);
    }

    @Test
    void getLatePaymentCharges_shouldDelegateCustomerAndLoanIds() {
        UUID loanId = UUID.randomUUID();
        when(loanService.getLatePaymentCharges("customer-subject", loanId)).thenReturn(List.of());
        assertTrue(controller.getLatePaymentCharges(loanId, jwt).isEmpty());
        verify(loanService).getLatePaymentCharges("customer-subject", loanId);
    }

    @Test
    void getLoanRepaymentSchedule_shouldDelegateCustomerAndLoanIds() {
        UUID loanId = UUID.randomUUID();
        when(loanService.getLoanRepaymentSchedule("customer-subject", loanId)).thenReturn(List.of());
        assertTrue(controller.getLoanRepaymentSchedule(loanId, jwt).isEmpty());
        verify(loanService).getLoanRepaymentSchedule("customer-subject", loanId);
    }
}
