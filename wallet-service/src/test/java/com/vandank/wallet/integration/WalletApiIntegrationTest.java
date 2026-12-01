package com.vandank.wallet.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

/** Full HTTP flows through security, controllers, services and a real Postgres. */
class WalletApiIntegrationTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;

    record Account(String token, String walletId) {
    }

    private Account signUpAndLogin(String name) throws Exception {
        String email = name + "-" + UUID.randomUUID() + "@example.com";
        String password = name + "-password";
        String signup = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "fullName": "%s", "password": "%s"}""".formatted(email, name, password)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Account(login(email, password), JsonPath.read(signup, "$.walletId"));
    }

    private String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s"}""".formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private ResultActions postJson(String url, String token, String key, String json) throws Exception {
        return mvc.perform(post(url).header("Authorization", "Bearer " + token)
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void depositWithdrawTransferAndStatement() throws Exception {
        Account alice = signUpAndLogin("alice");
        Account bob = signUpAndLogin("bob");

        postJson("/api/wallets/" + alice.walletId() + "/deposits", alice.token(), "dep-" + UUID.randomUUID(),
                "{\"amount\": 500}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceAfter").value(500.00));

        postJson("/api/wallets/" + alice.walletId() + "/withdrawals", alice.token(), "wd-" + UUID.randomUUID(),
                "{\"amount\": 49.50}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceAfter").value(450.50));

        postJson("/api/transfers", alice.token(), "tr-" + UUID.randomUUID(), """
                {"fromWalletId": "%s", "toWalletId": "%s", "amount": 150.25}"""
                .formatted(alice.walletId(), bob.walletId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.counterpartyWalletId").value(bob.walletId()))
                .andExpect(jsonPath("$.balanceAfter").value(300.25));

        mvc.perform(get("/api/wallets/" + bob.walletId()).header("Authorization", "Bearer " + bob.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(150.25));

        mvc.perform(get("/api/wallets/" + alice.walletId() + "/entries?size=2")
                        .header("Authorization", "Bearer " + alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].type").value("TRANSFER"))      // newest first
                .andExpect(jsonPath("$.content[1].type").value("WITHDRAWAL"));
    }

    @Test
    void replayingAnIdempotencyKeyDoesNotMoveMoneyTwice() throws Exception {
        Account carol = signUpAndLogin("carol");
        String key = "dep-" + UUID.randomUUID();
        String url = "/api/wallets/" + carol.walletId() + "/deposits";

        String first = postJson(url, carol.token(), key, "{\"amount\": 75}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String second = postJson(url, carol.token(), key, "{\"amount\": 75.00}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

        assertThat(second).isEqualTo(first);
        mvc.perform(get("/api/wallets/" + carol.walletId()).header("Authorization", "Bearer " + carol.token()))
                .andExpect(jsonPath("$.balance").value(75.00));

        postJson(url, carol.token(), key, "{\"amount\": 80}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("different request")));
    }

    @Test
    void usersCannotTouchOtherUsersWallets() throws Exception {
        Account owner = signUpAndLogin("owner");
        Account intruder = signUpAndLogin("intruder");
        postJson("/api/wallets/" + owner.walletId() + "/deposits", owner.token(), "d-" + UUID.randomUUID(),
                "{\"amount\": 10}").andExpect(status().isCreated());

        mvc.perform(get("/api/wallets/" + owner.walletId()).header("Authorization", "Bearer " + intruder.token()))
                .andExpect(status().isNotFound());
        postJson("/api/wallets/" + owner.walletId() + "/withdrawals", intruder.token(), "w-" + UUID.randomUUID(),
                "{\"amount\": 1}").andExpect(status().isNotFound());
        postJson("/api/transfers", intruder.token(), "t-" + UUID.randomUUID(), """
                {"fromWalletId": "%s", "toWalletId": "%s", "amount": 1}"""
                .formatted(owner.walletId(), intruder.walletId()))
                .andExpect(status().isNotFound());
    }

    @Test
    void overdraftIsRejectedAndNothingIsWritten() throws Exception {
        Account dan = signUpAndLogin("dan");
        postJson("/api/wallets/" + dan.walletId() + "/withdrawals", dan.token(), "w-" + UUID.randomUUID(),
                "{\"amount\": 0.01}")
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/wallets/" + dan.walletId() + "/entries")
                        .header("Authorization", "Bearer " + dan.token()))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void adminSeesAHealthyLedger() throws Exception {
        String adminToken = login("admin@test.local", "admin-test-password");
        mvc.perform(get("/api/admin/reconciliation").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthy").value(true))
                .andExpect(jsonPath("$.sumOfWalletBalances").value(0.00));
    }

    @Test
    void wrongPasswordIs401() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"admin@test.local\", \"password\": \"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
    }
}
