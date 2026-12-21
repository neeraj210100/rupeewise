package com.rupeewise;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class StatementApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private static final List<String> LINES = List.of(
            "ACME BANK Statement of Account",
            "Date Narration Chq./Ref.No. Value Dt Withdrawal Amt. Deposit Amt. Closing Balance",
            "01/12/26 Opening Balance 50,000.00",
            "01/12/26 UPI-SWIGGY-SWIGGY@YBL-1234567890 0000123456 01/12/26 450.50 49,549.50",
            "02/12/26 NEFT CR-ACME TECH-SALARY DEC 0000999 02/12/26 85,000.00 1,34,549.50");

    private static byte[] pdf(String userPassword) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 8);
                cs.setLeading(12);
                cs.newLineAtOffset(20, 750);
                for (String l : LINES) {
                    cs.showText(l);
                    cs.newLine();
                }
                cs.endText();
            }
            if (userPassword != null) {
                StandardProtectionPolicy policy = new StandardProtectionPolicy("owner-secret", userPassword, new AccessPermission());
                policy.setEncryptionKeyLength(128);
                doc.protect(policy);
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private String token() throws Exception {
        String body = "{\"name\":\"Asha\",\"email\":\"" + UUID.randomUUID() + "@example.com\",\"password\":\"supersecret1\"}";
        String res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("token").asText();
    }

    @Test
    void uploadPreviewThenImportThenDuplicatesAreFlagged() throws Exception {
        String token = token();
        MockMultipartFile file = new MockMultipartFile("file", "statement.pdf", "application/pdf", pdf(null));

        String res = mvc.perform(multipart("/api/statements/parse").file(file).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode preview = json.readTree(res);
        assertEquals(2, preview.get("rowCount").asInt());
        assertEquals(0, preview.get("duplicateCount").asInt());
        JsonNode first = preview.get("rows").get(0);
        assertEquals("EXPENSE", first.get("type").asText());
        assertEquals("FOOD", first.get("category").asText());
        assertEquals("UPI", first.get("paymentMode").asText());
        assertEquals("INCOME", preview.get("rows").get(1).get("type").asText());

        // nothing is saved by parsing
        mvc.perform(get("/api/dashboard").header("Authorization", "Bearer " + token)).andExpect(status().isOk());

        String importBody = "{\"items\":" + preview.get("rows").toString() + "}";
        mvc.perform(post("/api/statements/import").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(importBody))
                .andExpect(status().isOk());

        // same statement again: everything is flagged as already imported
        String again = mvc.perform(multipart("/api/statements/parse").file(file).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(2, json.readTree(again).get("duplicateCount").asInt());
    }

    @Test
    void passwordProtectedAndInvalidFiles() throws Exception {
        String token = token();
        byte[] locked = pdf("1234");

        mvc.perform(multipart("/api/statements/parse").file(new MockMultipartFile("file", "s.pdf", "application/pdf", locked))
                .header("Authorization", "Bearer " + token)).andExpect(status().isUnprocessableEntity());
        mvc.perform(multipart("/api/statements/parse").file(new MockMultipartFile("file", "s.pdf", "application/pdf", locked))
                .param("password", "wrong").header("Authorization", "Bearer " + token)).andExpect(status().isUnprocessableEntity());
        mvc.perform(multipart("/api/statements/parse").file(new MockMultipartFile("file", "s.pdf", "application/pdf", locked))
                .param("password", "1234").header("Authorization", "Bearer " + token)).andExpect(status().isOk());

        mvc.perform(multipart("/api/statements/parse")
                .file(new MockMultipartFile("file", "x.pdf", "application/pdf", "not a pdf".getBytes()))
                .header("Authorization", "Bearer " + token)).andExpect(status().isUnprocessableEntity());
        mvc.perform(multipart("/api/statements/parse")).andExpect(status().isUnauthorized());
    }
}
