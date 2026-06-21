package com.vijay.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vijay.account.dto.TransactionRequest;
import com.vijay.account.entity.TransactionType;
import com.vijay.account.repository.AccountTransactionRepository;
import com.vijay.account.service.AccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AccountServiceApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private AccountTransactionRepository transactionRepository;

	@Autowired
	private AccountService accountService;

	@BeforeEach
	void cleanDatabase() {
		transactionRepository.deleteAll();
	}

	@Test
	void contextLoads() {
	}

	@Test
	void postTransactionCreatesTransaction() throws Exception {
		mockMvc.perform(MockMvcRequestBuilders.post("/accounts/acct-123/transactions")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json(transactionRequest("evt-001", TransactionType.CREDIT, "150.00", "2026-05-15T14:02:11Z"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.eventId").value("evt-001"))
				.andExpect(jsonPath("$.accountId").value("acct-123"))
				.andExpect(jsonPath("$.type").value("CREDIT"))
				.andExpect(jsonPath("$.amount").value(150.00))
				.andExpect(jsonPath("$.currency").value("USD"))
				.andExpect(jsonPath("$.status").value("APPLIED"));

		assertThat(transactionRepository.count()).isEqualTo(1);
	}

	@Test
	void duplicateEventIdDoesNotCreateDuplicateTransaction() throws Exception {
		String requestJson = json(transactionRequest("evt-duplicate", TransactionType.CREDIT, "25.00", "2026-05-15T14:02:11Z"));

		mockMvc.perform(MockMvcRequestBuilders.post("/accounts/acct-123/transactions")
						.contentType(MediaType.APPLICATION_JSON)
						.content(requestJson))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("APPLIED"));

		mockMvc.perform(MockMvcRequestBuilders.post("/accounts/acct-123/transactions")
						.contentType(MediaType.APPLICATION_JSON)
						.content(requestJson))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DUPLICATE"));

		assertThat(transactionRepository.count()).isEqualTo(1);
	}

	@Test
	void balanceEqualsCreditsMinusDebits() throws Exception {
		postTransaction("acct-balance", "evt-credit", TransactionType.CREDIT, "100.00", "2026-05-15T14:02:11Z");
		postTransaction("acct-balance", "evt-debit", TransactionType.DEBIT, "35.50", "2026-05-15T14:03:11Z");

		mockMvc.perform(MockMvcRequestBuilders.get("/accounts/acct-balance/balance"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accountId").value("acct-balance"))
				.andExpect(jsonPath("$.balance").value(64.50))
				.andExpect(jsonPath("$.currency").value("USD"));
	}

	@Test
	void outOfOrderEventTimestampsAreReturnedChronologicallyByService() throws Exception {
		postTransaction("acct-ordered", "evt-late", TransactionType.CREDIT, "10.00", "2026-05-15T14:05:11Z");
		postTransaction("acct-ordered", "evt-early", TransactionType.CREDIT, "20.00", "2026-05-15T14:01:11Z");
		postTransaction("acct-ordered", "evt-middle", TransactionType.DEBIT, "5.00", "2026-05-15T14:03:11Z");

		var transactions = accountService.getTransactionsOrderedByEventTimestamp("acct-ordered", "trace-test");

		assertThat(transactions)
				.extracting("eventId")
				.containsExactly("evt-early", "evt-middle", "evt-late");
	}

	@Test
	void validationRejectsMissingFields() throws Exception {
		mockMvc.perform(MockMvcRequestBuilders.post("/accounts/acct-123/transactions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("eventId is required")))
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("type is required")))
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("amount is required")))
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("currency is required")))
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("eventTimestamp is required")));
	}

	@ParameterizedTest
	@ValueSource(strings = {"0.00", "-1.00"})
	void validationRejectsZeroOrNegativeAmount(String amount) throws Exception {
		mockMvc.perform(MockMvcRequestBuilders.post("/accounts/acct-123/transactions")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json(transactionRequest("evt-invalid-" + amount, TransactionType.CREDIT, amount, "2026-05-15T14:02:11Z"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("amount must be greater than 0")));
	}

	@Test
	void traceIdRequestHeaderIsReturnedInResponse() throws Exception {
		mockMvc.perform(MockMvcRequestBuilders.post("/accounts/acct-123/transactions")
						.header("X-Trace-Id", "trace-abc-123")
						.contentType(MediaType.APPLICATION_JSON)
						.content(json(transactionRequest("evt-trace", TransactionType.CREDIT, "10.00", "2026-05-15T14:02:11Z"))))
				.andExpect(status().isCreated())
				.andExpect(header().string("X-Trace-Id", "trace-abc-123"))
				.andExpect(jsonPath("$.traceId").value("trace-abc-123"));
	}

	@Test
	void healthReturnsUp() throws Exception {
		mockMvc.perform(MockMvcRequestBuilders.get("/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.service").value("account-service"))
				.andExpect(jsonPath("$.database").value("UP"));
	}

	@Test
	void metricsReturnsTransactionCounts() throws Exception {
		postTransaction("acct-one", "evt-credit-one", TransactionType.CREDIT, "10.00", "2026-05-15T14:01:11Z");
		postTransaction("acct-one", "evt-debit-one", TransactionType.DEBIT, "3.00", "2026-05-15T14:02:11Z");
		postTransaction("acct-two", "evt-credit-two", TransactionType.CREDIT, "7.00", "2026-05-15T14:03:11Z");

		mockMvc.perform(MockMvcRequestBuilders.get("/metrics"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.service").value("account-service"))
				.andExpect(jsonPath("$.totalTransactionCount").value(3))
				.andExpect(jsonPath("$.creditTransactionCount").value(2))
				.andExpect(jsonPath("$.debitTransactionCount").value(1))
				.andExpect(jsonPath("$.uniqueAccountCount").value(2));
	}

	@Test
	void accountDetailsReturnsRecentTransactions() throws Exception {
		postTransaction("acct-details", "evt-001", TransactionType.CREDIT, "10.00", "2026-05-15T14:01:11Z");
		postTransaction("acct-details", "evt-002", TransactionType.DEBIT, "3.00", "2026-05-15T14:02:11Z");

		mockMvc.perform(MockMvcRequestBuilders.get("/accounts/acct-details"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accountId").value("acct-details"))
				.andExpect(jsonPath("$.balance").value(7.00))
				.andExpect(jsonPath("$.recentTransactions", hasSize(2)));
	}

	private void postTransaction(
			String accountId,
			String eventId,
			TransactionType type,
			String amount,
			String eventTimestamp
	) throws Exception {
		mockMvc.perform(MockMvcRequestBuilders.post("/accounts/{accountId}/transactions", accountId)
						.contentType(MediaType.APPLICATION_JSON)
						.content(json(transactionRequest(eventId, type, amount, eventTimestamp))))
				.andExpect(status().isCreated());
	}

	private TransactionRequest transactionRequest(
			String eventId,
			TransactionType type,
			String amount,
			String eventTimestamp
	) {
		return new TransactionRequest(
				eventId,
				type,
				new BigDecimal(amount),
				"USD",
				Instant.parse(eventTimestamp),
				Map.of("source", "test")
		);
	}

	private String json(Object value) throws Exception {
		return objectMapper.writeValueAsString(value);
	}
}
