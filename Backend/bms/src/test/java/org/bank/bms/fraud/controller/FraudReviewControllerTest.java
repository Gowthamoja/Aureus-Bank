package org.bank.bms.fraud.controller;

import org.bank.bms.fraud.dto.FraudReviewResponseDto;
import org.bank.bms.fraud.dto.FraudInvestigationDetailsDto;
import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.fraud.service.FraudReviewService;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.Jwt;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FraudReviewControllerTest {

    @Mock
    private FraudReviewService fraudReviewService;

    private FraudReviewController controller;
    private UUID transactionId;
    private FraudReviewResponseDto responseDto;
    private Jwt jwt;

    @BeforeEach
    void setUp() {
        controller = new FraudReviewController(fraudReviewService);
        transactionId = UUID.randomUUID();
        responseDto = new FraudReviewResponseDto(
                transactionId,
                TransactionType.TRANSFER,
                "SRC-001",
                "DST-001",
                new BigDecimal("2500.00"),
                75,
                FraudStatus.HOLD,
                TransactionStatus.PENDING,
                OffsetDateTime.now(),
                List.of("High transaction risk")
        );
        jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject("staff-subject-123")
                .build();
    }

    @Test
    void getReviewQueue_shouldReturnServicePage() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<FraudReviewResponseDto> page = new PageImpl<>(List.of(responseDto));
        when(fraudReviewService.getPendingReviewQueue(pageable)).thenReturn(page);

        ResponseEntity<Page<FraudReviewResponseDto>> response = controller.getReviewQueue(pageable);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isSameAs(page);
        verify(fraudReviewService).getPendingReviewQueue(pageable);
    }

    @Test
    void getInvestigationDetails_shouldPassStaffIdentityAndClientIp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.168.1.22");
        FraudInvestigationDetailsDto details = new FraudInvestigationDetailsDto(
                transactionId,
                TransactionType.TRANSFER,
                "SRC-001",
                "Test Customer",
                "+919876543210",
                "customer@example.com"
        );
        when(fraudReviewService.getInvestigationDetails(
                transactionId, "staff-subject-123", "192.168.1.22"
        )).thenReturn(details);

        ResponseEntity<FraudInvestigationDetailsDto> response =
                controller.getInvestigationDetails(transactionId, jwt, request);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isSameAs(details);
        verify(fraudReviewService).getInvestigationDetails(
                transactionId, "staff-subject-123", "192.168.1.22"
        );
    }

    @Test
    void approveTransaction_shouldPassTransactionIdStaffSubjectAndClientIp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.168.1.20");
        when(fraudReviewService.approveTransaction(transactionId, "staff-subject-123", "192.168.1.20"))
                .thenReturn(responseDto);

        ResponseEntity<FraudReviewResponseDto> response =
                controller.approveTransaction(transactionId, jwt, request);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isSameAs(responseDto);
        verify(fraudReviewService).approveTransaction(
                transactionId, "staff-subject-123", "192.168.1.20"
        );
    }

    @Test
    void rejectTransaction_shouldPassProvidedReasonAndClientIp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.168.1.21");
        Map<String, String> body = Map.of("reason", "Suspicious activity");
        when(fraudReviewService.rejectTransaction(
                transactionId, "staff-subject-123", "Suspicious activity", "192.168.1.21"
        )).thenReturn(responseDto);

        ResponseEntity<FraudReviewResponseDto> response =
                controller.rejectTransaction(transactionId, body, jwt, request);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        verify(fraudReviewService).rejectTransaction(
                transactionId, "staff-subject-123", "Suspicious activity", "192.168.1.21"
        );
    }

    @Test
    void rejectTransaction_shouldUseDefaultReasonWhenBodyIsNull() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        when(fraudReviewService.rejectTransaction(
                transactionId, "staff-subject-123",
                "Manual fraud rejection by bank staff", "127.0.0.1"
        )).thenReturn(responseDto);

        controller.rejectTransaction(transactionId, null, jwt, request);

        verify(fraudReviewService).rejectTransaction(
                transactionId, "staff-subject-123",
                "Manual fraud rejection by bank staff", "127.0.0.1"
        );
    }

    @Test
    void rejectTransaction_shouldUseDefaultReasonWhenReasonKeyIsMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        when(fraudReviewService.rejectTransaction(
                transactionId, "staff-subject-123",
                "Manual fraud rejection by bank staff", "127.0.0.1"
        )).thenReturn(responseDto);

        controller.rejectTransaction(transactionId, Map.of("comment", "not a reason"), jwt, request);

        verify(fraudReviewService).rejectTransaction(
                transactionId, "staff-subject-123",
                "Manual fraud rejection by bank staff", "127.0.0.1"
        );
    }
}
