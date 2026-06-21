package com.vijay.account.service;

import com.vijay.account.dto.AccountBalanceResponse;
import com.vijay.account.dto.AccountDetailsResponse;
import com.vijay.account.dto.TransactionRequest;
import com.vijay.account.dto.TransactionResponse;
import com.vijay.account.entity.AccountTransaction;
import com.vijay.account.repository.AccountTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class AccountService {

    private static final String STATUS_APPLIED = "APPLIED";
    private static final String STATUS_DUPLICATE = "DUPLICATE";
    private static final String DEFAULT_CURRENCY = "UNKNOWN";

    private final AccountTransactionRepository transactionRepository;

    public AccountService(AccountTransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    @Transactional
    public TransactionResponse applyTransaction(String accountId, TransactionRequest request, String traceId) {
        return transactionRepository.findByEventId(request.eventId())
                .map(existingTransaction -> toTransactionResponse(existingTransaction, traceId, STATUS_DUPLICATE))
                .orElseGet(() -> {
                    AccountTransaction transaction = new AccountTransaction(
                            request.eventId(),
                            accountId,
                            request.type(),
                            request.amount(),
                            request.currency(),
                            request.eventTimestamp(),
                            traceId
                    );

                    AccountTransaction savedTransaction = transactionRepository.save(transaction);
                    return toTransactionResponse(savedTransaction, traceId, STATUS_APPLIED);
                });
    }

    @Transactional(readOnly = true)
    public AccountBalanceResponse getBalance(String accountId, String traceId) {
        BigDecimal balance = calculateBalance(accountId);
        String currency = resolveCurrency(accountId);

        return new AccountBalanceResponse(accountId, balance, currency, traceId);
    }

    @Transactional(readOnly = true)
    public AccountDetailsResponse getAccountDetails(String accountId, String traceId) {
        BigDecimal balance = calculateBalance(accountId);
        String currency = resolveCurrency(accountId);
        List<TransactionResponse> recentTransactions = transactionRepository
                .findTop10ByAccountIdOrderByEventTimestampDesc(accountId)
                .stream()
                .map(transaction -> toTransactionResponse(transaction, traceId, STATUS_APPLIED))
                .toList();

        return new AccountDetailsResponse(accountId, balance, currency, recentTransactions);
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> getTransactionsOrderedByEventTimestamp(String accountId, String traceId) {
        return transactionRepository.findByAccountIdOrderByEventTimestampAsc(accountId)
                .stream()
                .map(transaction -> toTransactionResponse(transaction, traceId, STATUS_APPLIED))
                .toList();
    }

    private BigDecimal calculateBalance(String accountId) {
        BigDecimal credits = transactionRepository.sumCreditsByAccountId(accountId);
        BigDecimal debits = transactionRepository.sumDebitsByAccountId(accountId);

        return credits.subtract(debits);
    }

    private String resolveCurrency(String accountId) {
        return transactionRepository.findTop10ByAccountIdOrderByEventTimestampDesc(accountId)
                .stream()
                .findFirst()
                .map(AccountTransaction::getCurrency)
                .orElse(DEFAULT_CURRENCY);
    }

    private TransactionResponse toTransactionResponse(
            AccountTransaction transaction,
            String traceId,
            String status
    ) {
        return new TransactionResponse(
                transaction.getEventId(),
                transaction.getAccountId(),
                transaction.getType(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getEventTimestamp(),
                traceId,
                status
        );
    }
}
