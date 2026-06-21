package com.vijay.account.service;

import com.vijay.account.dto.AccountBalanceResponse;
import com.vijay.account.dto.AccountDetailsResponse;
import com.vijay.account.dto.MetricsResponse;
import com.vijay.account.dto.TransactionRequest;
import com.vijay.account.dto.TransactionResponse;
import com.vijay.account.entity.AccountTransaction;
import com.vijay.account.entity.TransactionType;
import com.vijay.account.repository.AccountTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private static final String SERVICE_NAME = "account-service";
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
                .map(existingTransaction -> {
                    log.info(
                            "duplicate transaction received eventId={} accountId={}",
                            request.eventId(),
                            accountId
                    );
                    return toTransactionResponse(existingTransaction, traceId, STATUS_DUPLICATE);
                })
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
                    log.info(
                            "transaction applied eventId={} accountId={} type={} amount={} currency={}",
                            savedTransaction.getEventId(),
                            savedTransaction.getAccountId(),
                            savedTransaction.getType(),
                            savedTransaction.getAmount(),
                            savedTransaction.getCurrency()
                    );
                    return toTransactionResponse(savedTransaction, traceId, STATUS_APPLIED);
                });
    }

    @Transactional(readOnly = true)
    public AccountBalanceResponse getBalance(String accountId, String traceId) {
        log.info("balance lookup requested accountId={}", accountId);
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
    public MetricsResponse getMetrics() {
        return new MetricsResponse(
                SERVICE_NAME,
                transactionRepository.count(),
                transactionRepository.countByType(TransactionType.CREDIT),
                transactionRepository.countByType(TransactionType.DEBIT),
                transactionRepository.countDistinctAccountIds()
        );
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
