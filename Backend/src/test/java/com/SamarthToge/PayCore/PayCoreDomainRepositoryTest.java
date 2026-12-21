package com.SamarthToge.PayCore;

import com.SamarthToge.PayCore.model.Account;
import com.SamarthToge.PayCore.model.Goal;
import com.SamarthToge.PayCore.model.Loan;
import com.SamarthToge.PayCore.model.LoanDirection;
import com.SamarthToge.PayCore.model.RecordStatus;
import com.SamarthToge.PayCore.model.Transaction;
import com.SamarthToge.PayCore.model.TransactionType;
import com.SamarthToge.PayCore.repository.AccountRepository;
import com.SamarthToge.PayCore.repository.GoalRepository;
import com.SamarthToge.PayCore.repository.LoanRepository;
import com.SamarthToge.PayCore.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PayCoreDomainRepositoryTest {

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private GoalRepository goalRepository;

    @Autowired
    private LoanRepository loanRepository;

    @Test
    void accountCreditAndDebitEnforceIntegerPaiseInvariants() {
        Account account = Account.builder()
                .userId(UUID.randomUUID())
                .name("Primary UPI")
                .accountType("UPI")
                .balancePaise(10_000L)
                .build();

        account.credit(5_050L);
        assertEquals(15_050L, account.getBalancePaise());

        account.debit(2_500L);
        assertEquals(12_550L, account.getBalancePaise());

        assertThrows(IllegalStateException.class, () -> account.debit(20_000L));
        assertThrows(IllegalArgumentException.class, () -> account.credit(0L));
    }

    @Test
    void goalAndLoanTransitionsUpdateStatusWhenTargetsMet() {
        UUID userId = UUID.randomUUID();
        Goal goal = Goal.builder()
                .userId(userId)
                .title("Emergency Fund")
                .category("Savings")
                .targetAmountPaise(100_000L)
                .targetDate(LocalDate.now().plusMonths(6))
                .build();
        goal.contribute(40_000L);
        assertEquals(RecordStatus.ACTIVE, goal.getStatus());
        goal.contribute(60_000L);
        assertEquals(RecordStatus.COMPLETED, goal.getStatus());

        Loan loan = Loan.builder()
                .userId(userId)
                .counterpartyName("Aarav")
                .direction(LoanDirection.LENT)
                .category("Friends")
                .amountPaise(50_000L)
                .build();
        loan.recordPayment(20_000L);
        assertEquals(RecordStatus.ACTIVE, loan.getStatus());
        assertThrows(IllegalArgumentException.class, () -> loan.recordPayment(40_000L));
        loan.recordPayment(30_000L);
        assertEquals(RecordStatus.SETTLED, loan.getStatus());
    }

    @Test
    void repositoriesPersistAndQueryByUserScope() {
        UUID userId = UUID.randomUUID();
        Account savedAccount = accountRepository.save(Account.builder()
                .userId(userId)
                .name("Main Bank")
                .balancePaise(250_000L)
                .build());

        Transaction savedTx = transactionRepository.save(Transaction.builder()
                .userId(userId)
                .account(savedAccount)
                .type(TransactionType.EXPENSE)
                .categoryName("Groceries")
                .amountPaise(45_000L)
                .description("Weekly market")
                .build());

        goalRepository.save(Goal.builder()
                .userId(userId)
                .title("Laptop")
                .category("Tech")
                .targetAmountPaise(500_000L)
                .build());

        loanRepository.save(Loan.builder()
                .userId(userId)
                .counterpartyName("Rohan")
                .direction(LoanDirection.BORROWED)
                .category("Personal")
                .amountPaise(15_000L)
                .build());

        assertNotNull(savedTx.getCreatedAt());
        List<Transaction> userTxs = transactionRepository.findByUserIdOrderByOccurredAtDesc(userId);
        assertEquals(1, userTxs.size());
        assertEquals("Main Bank", userTxs.get(0).getAccount().getName());
        assertEquals(1, goalRepository.findByUserIdAndStatus(userId, RecordStatus.ACTIVE).size());
        assertEquals(1, loanRepository.findByUserIdAndCounterpartyNameContainingIgnoreCase(userId, "roh").size());
    }
}
