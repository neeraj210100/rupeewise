package com.rupeewise;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class ApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private String register(String email) throws Exception {
        String body = "{\"name\":\"Asha\",\"email\":\"" + email + "\",\"password\":\"supersecret1\"}";
        String res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("token").asText();
    }

    private JsonNode fetch(String url, String token) throws Exception {
        String res = mvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(res);
    }

    @Test
    void apiRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/dashboard").header("Authorization", "Bearer not-a-token")).andExpect(status().isUnauthorized());
    }

    @Test
    void registerLoginAndRejectBadCredentials() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        register(email);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"X\",\"email\":\"" + email.toUpperCase() + "\",\"password\":\"supersecret1\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"wrong-password\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"supersecret1\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"X\",\"email\":\"bad\",\"password\":\"short\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void transactionsFeedDashboardAndAreIsolatedPerUser() throws Exception {
        String token = register(UUID.randomUUID() + "@example.com");
        String other = register(UUID.randomUUID() + "@example.com");
        String today = LocalDate.now(com.rupeewise.util.Dates.IST).toString();

        mvc.perform(post("/api/transactions").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"INCOME\",\"amount\":50000,\"description\":\"Salary\",\"date\":\"" + today + "\"}"))
                .andExpect(status().isCreated());
        String created = mvc.perform(post("/api/transactions").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"EXPENSE\",\"amount\":450.50,\"description\":\"Swiggy dinner\",\"date\":\"" + today + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        JsonNode txn = json.readTree(created);
        assertEquals("FOOD", txn.get("category").asText()); // auto-categorised

        JsonNode dash = fetch("/api/dashboard", token);
        assertEquals(50000, dash.get("income").asInt());
        assertEquals(450.5, dash.get("expense").asDouble(), 0.001);
        assertEquals(1, dash.get("categoryBreakdown").size());
        assertTrue(dash.get("health").get("score").asInt() > 0);

        // cache is evicted on write
        mvc.perform(post("/api/transactions").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"EXPENSE\",\"amount\":1000,\"category\":\"RENT\",\"date\":\"" + today + "\"}")).andExpect(status().isCreated());
        assertEquals(1450.5, fetch("/api/dashboard", token).get("expense").asDouble(), 0.001);

        // other user sees nothing and cannot touch it
        assertEquals(0, fetch("/api/dashboard", other).get("income").asInt());
        mvc.perform(delete("/api/transactions/" + txn.get("id").asLong()).header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());

        // validation: category of wrong kind / bad amount
        mvc.perform(post("/api/transactions").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"EXPENSE\",\"amount\":10,\"category\":\"SALARY\",\"date\":\"" + today + "\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/transactions").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"EXPENSE\",\"amount\":-5,\"date\":\"" + today + "\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void budgetsGoalsSubscriptionsAndDemoData() throws Exception {
        String token = register(UUID.randomUUID() + "@example.com");
        mvc.perform(post("/api/demo/seed").header("Authorization", "Bearer " + token)).andExpect(status().isNoContent());
        mvc.perform(post("/api/demo/seed").header("Authorization", "Bearer " + token)).andExpect(status().isConflict());

        assertEquals(5, fetch("/api/budgets", token).size());
        JsonNode goals = fetch("/api/goals", token);
        assertEquals(3, goals.size());
        assertTrue(fetch("/api/subscriptions", token).size() >= 5);
        assertFalse(fetch("/api/insights", token).isEmpty());

        long goalId = goals.get(0).get("id").asLong();
        String res = mvc.perform(post("/api/goals/" + goalId + "/contribute").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":5000}")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(100000, json.readTree(res).get("savedAmount").asInt());

        mvc.perform(put("/api/budgets").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"category\":\"FOOD\",\"monthlyLimit\":9000}")).andExpect(status().isNoContent());
        assertEquals(5, fetch("/api/budgets", token).size()); // upsert, not duplicate
    }
}
