package org.bank.bms.loan.repository;

import jakarta.persistence.EntityManager;
import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.loan.entity.Loan;
import org.bank.bms.loan.entity.LoanStatus;
import org.bank.bms.loan.entity.LoanType;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;

import java.math.BigDecimal;
import java.util.UUID;

final class LoanRepositoryTestData {
    private LoanRepositoryTestData() {}

    static Loan persistLoan(EntityManager em, LoanStatus status) {
        String suffix = UUID.randomUUID().toString();
        User user = new User("loan-test-" + suffix, "loan-test-" + suffix + "@example.com");
        em.persist(user);

        Customer customer = new Customer(user, "Test", "Borrower", null,
                "9876543210", "Test Road", "Hyderabad", "500001");
        em.persist(customer);

        Account account = new Account();
        account.setCustomer(customer);
        account.setAccountNumber("9" + suffix.replace("-", "").substring(0, 11));
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCurrency("INR");
        em.persist(account);

        Loan loan = new Loan();
        loan.setCustomer(customer);
        loan.setDisbursementAccount(account);
        loan.setLoanType(LoanType.PERSONAL);
        loan.setRequestedAmount(new BigDecimal("50000.00"));
        loan.setApprovedAmount(new BigDecimal("40000.00"));
        loan.setAnnualInterestRate(new BigDecimal("12.00"));
        loan.setTenureMonths(12);
        loan.setEmiAmount(new BigDecimal("3550.00"));
        loan.setOutstandingAmount(new BigDecimal("30000.00"));
        loan.setStatus(status);
        loan.setPurpose("Test loan");
        em.persist(loan);
        em.flush();
        return loan;
    }
}
