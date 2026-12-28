package com.hpcl.fs.training;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for the four portal enhancements: 8-digit employee-number search,
 * whole-department attendance selection, forgot/reset password and audit undo / recovery.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fsportal-features;MODE=Oracle;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=FALSE;DEFAULT_NULL_ORDERING=HIGH",
        "app.mail.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FeatureIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private static String token;

    // ------------------------------------------------------------------ helpers

    private String auth() throws Exception {
        if (token == null) {
            MvcResult res = mvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"fs.officer\",\"password\":\"Fs@12345\"}"))
                    .andExpect(status().isOk())
                    .andReturn();
            token = json.readTree(res.getResponse().getContentAsString()).get("token").asText();
        }
        return token;
    }

    private JsonNode read(MvcResult res) throws Exception {
        return json.readTree(res.getResponse().getContentAsString());
    }

    private JsonNode getJson(String url) throws Exception {
        MvcResult res = mvc.perform(get(url).header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk())
                .andReturn();
        return read(res);
    }

    private JsonNode postJson(String url, String body) throws Exception {
        MvcResult res = mvc.perform(post(url).header("Authorization", "Bearer " + auth())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is2xxSuccessful())
                .andReturn();
        return read(res);
    }

    private JsonNode publicPost(String url, String body) throws Exception {
        MvcResult res = mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is2xxSuccessful())
                .andReturn();
        return read(res);
    }

    private JsonNode publicGet(String url) throws Exception {
        MvcResult res = mvc.perform(get(url)).andExpect(status().isOk()).andReturn();
        return read(res);
    }

    private JsonNode undo(String auditId) throws Exception {
        MvcResult res = mvc.perform(post("/api/audit/" + auditId + "/undo")
                        .header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk())
                .andReturn();
        return read(res);
    }

    private JsonNode findAudit(JsonNode pageContent, String action, String entityId) {
        for (JsonNode entry : pageContent) {
            if (action.equals(entry.get("action").asText())
                    && (entityId == null || entityId.equals(entry.path("entityId").asText()))) {
                return entry;
            }
        }
        return null;
    }

    private JsonNode latestAudit(String action, String entityId, String extraQuery) throws Exception {
        JsonNode page = getJson("/api/audit?size=100&page=0" + (extraQuery == null ? "" : "&" + extraQuery));
        JsonNode found = findAudit(page.get("content"), action, entityId);
        assertThat(found).as("audit entry " + action + " for " + entityId).isNotNull();
        return found;
    }

    private String createSession(String typeId, String attendeesJson) throws Exception {
        String today = LocalDate.now().toString();
        JsonNode session = postJson("/api/sessions", """
                {"trainingTypeId":"%s","dateFrom":"%s","dateTo":"%s","duration":"1 day","venue":"F&S Training Hall",
                 "trainers":[{"name":"Guest Faculty"}],"attendees":%s}""".formatted(typeId, today, today, attendeesJson));
        return session.get("id").asText();
    }

    // ------------------------------------------------------------------ tests

    @Test
    @Order(1)
    void employeeNumberSearchIsLimitedToEightDigitsAndDepartmentLookupReturnsActiveEmployees() throws Exception {
        // A 9+ digit query is trimmed to its first 8 digits and still finds the employee.
        MvcResult quick = mvc.perform(get("/api/employees/search").param("q", "900001099").param("limit", "5")
                        .header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk()).andReturn();
        JsonNode quickList = read(quick);
        assertThat(quickList.size()).isEqualTo(1);
        assertThat(quickList.get(0).get("empNo").asText()).isEqualTo("90000109");

        MvcResult quickAlpha = mvc.perform(get("/api/employees/search").param("q", "90000109xyz").param("limit", "5")
                        .header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk()).andReturn();
        assertThat(read(quickAlpha).get(0).get("empNo").asText()).isEqualTo("90000109");

        MvcResult page = mvc.perform(get("/api/employees").param("q", "900001099").param("page", "0").param("size", "10")
                        .header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk()).andReturn();
        JsonNode pageJson = read(page);
        assertThat(pageJson.get("content").size()).isGreaterThanOrEqualTo(1);
        assertThat(pageJson.get("content").get(0).get("empNo").asText()).isEqualTo("90000109");

        // Name searches are unchanged.
        MvcResult byName = mvc.perform(get("/api/employees/search").param("q", "Rajesh").param("limit", "10")
                        .header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk()).andReturn();
        assertThat(read(byName).size()).isGreaterThanOrEqualTo(1);

        // Departments list and whole-department lookup.
        JsonNode departments = getJson("/api/employees/departments");
        assertThat(departments.size()).isGreaterThan(0);
        String department = "Operations";
        boolean hasOperations = false;
        for (JsonNode d : departments) {
            if ("Operations".equals(d.asText())) hasOperations = true;
        }
        if (!hasOperations) department = departments.get(0).asText();

        MvcResult dept = mvc.perform(get("/api/employees/by-department").param("department", department)
                        .header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk()).andReturn();
        JsonNode deptEmployees = read(dept);
        assertThat(deptEmployees.size()).isGreaterThan(0);
        String previousEmpNo = "";
        for (JsonNode e : deptEmployees) {
            assertThat(e.get("department").asText()).isEqualTo(department);
            assertThat(e.get("active").asBoolean()).isTrue();
            assertThat(e.get("empNo").asText()).isGreaterThan(previousEmpNo);
            previousEmpNo = e.get("empNo").asText();
        }

        // Blank / unknown department returns an empty list.
        MvcResult unknown = mvc.perform(get("/api/employees/by-department").param("department", "No Such Department")
                        .header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk()).andReturn();
        assertThat(read(unknown).size()).isZero();
    }

    @Test
    @Order(2)
    void forgotPasswordDemoFlowIsSingleUseAndAudited() throws Exception {
        // Unknown account: no token or link is leaked.
        JsonNode unknown = publicPost("/api/auth/forgot-password", "{\"identifier\":\"no.such.officer\"}");
        assertThat(unknown.get("mailSent").asBoolean()).isFalse();
        assertThat(unknown.get("demoLinkAvailable").asBoolean()).isFalse();
        assertThat(unknown.get("resetToken").isNull()).isTrue();
        assertThat(unknown.get("resetLink").isNull()).isTrue();

        // Known account with mail disabled: a demo token + link is returned.
        JsonNode forgot = publicPost("/api/auth/forgot-password", "{\"identifier\":\"fs.officer\"}");
        assertThat(forgot.get("mailSent").asBoolean()).isFalse();
        assertThat(forgot.get("demoLinkAvailable").asBoolean()).isTrue();
        String resetToken = forgot.get("resetToken").asText();
        assertThat(resetToken).isNotBlank();
        assertThat(forgot.get("resetLink").asText()).contains("/reset-password?token=" + resetToken);

        JsonNode validation = publicGet("/api/auth/reset-password/validate?token=" + resetToken);
        assertThat(validation.get("valid").asBoolean()).isTrue();
        assertThat(validation.get("username").asText()).isEqualTo("fs.officer");

        // Short password is rejected and does not consume the token.
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + resetToken + "\",\"newPassword\":\"short\"}"))
                .andExpect(status().isBadRequest());
        assertThat(publicGet("/api/auth/reset-password/validate?token=" + resetToken).get("valid").asBoolean()).isTrue();

        // Valid reset changes the password and consumes the token.
        publicPost("/api/auth/reset-password", "{\"token\":\"" + resetToken + "\",\"newPassword\":\"NewPass@2026\"}");
        assertThat(publicGet("/api/auth/reset-password/validate?token=" + resetToken).get("valid").asBoolean()).isFalse();
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + resetToken + "\",\"newPassword\":\"AnotherPass@2026\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"fs.officer\",\"password\":\"Fs@12345\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"fs.officer\",\"password\":\"NewPass@2026\"}"))
                .andExpect(status().isOk());

        // A newer reset request invalidates the previous unused link; reset back using the latest link.
        String firstToken = publicPost("/api/auth/forgot-password", "{\"identifier\":\"fs.officer\"}").get("resetToken").asText();
        JsonNode byEmail = publicPost("/api/auth/forgot-password", "{\"identifier\":\"fs.officer@hpcl.in\"}");
        String secondToken = byEmail.get("resetToken").asText();
        assertThat(secondToken).isNotBlank().isNotEqualTo(firstToken);
        assertThat(publicGet("/api/auth/reset-password/validate?token=" + firstToken).get("valid").asBoolean()).isFalse();
        assertThat(publicGet("/api/auth/reset-password/validate?token=" + secondToken).get("valid").asBoolean()).isTrue();
        publicPost("/api/auth/reset-password", "{\"token\":\"" + secondToken + "\",\"newPassword\":\"Fs@12345\"}");
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"fs.officer\",\"password\":\"Fs@12345\"}"))
                .andExpect(status().isOk());

        // The reset flow is recorded in the audit log.
        JsonNode audit = getJson("/api/audit?category=AUTH&q=PASSWORD_RESET&size=100");
        assertThat(audit.get("totalElements").asInt()).isGreaterThanOrEqualTo(2);
        boolean requested = false;
        boolean completed = false;
        for (JsonNode entry : audit.get("content")) {
            if ("PASSWORD_RESET_REQUESTED".equals(entry.get("action").asText())) requested = true;
            if ("PASSWORD_RESET_COMPLETED".equals(entry.get("action").asText())) completed = true;
        }
        assertThat(requested).isTrue();
        assertThat(completed).isTrue();
    }

    @Test
    @Order(3)
    void auditLogRecordsActionsAndSupportsUndoAndRecovery() throws Exception {
        JsonNode types = getJson("/api/training-types");
        String typeId = null;
        String secondTypeId = null;
        for (JsonNode t : types) {
            if (!t.get("other").asBoolean() && t.get("active").asBoolean() && t.get("questionCount").asInt() >= 10) {
                if ("Work Permit Refresher Training".equals(t.get("name").asText())) typeId = t.get("id").asText();
                if (secondTypeId == null) secondTypeId = t.get("id").asText();
            }
        }
        assertThat(typeId).isNotNull();
        if (secondTypeId == null) secondTypeId = typeId;

        // --- Session create can be undone -------------------------------------------------
        String sessionId = createSession(typeId, "[]");
        JsonNode list = getJson("/api/audit?category=SESSION&size=100");
        JsonNode createdEntry = findAudit(list.get("content"), "SESSION_CREATED", sessionId);
        assertThat(createdEntry).isNotNull();
        assertThat(createdEntry.get("undoable").asBoolean()).isTrue();
        assertThat(createdEntry.get("canUndo").asBoolean()).isTrue();
        assertThat(createdEntry.get("undone").asBoolean()).isFalse();
        assertThat(createdEntry.get("actor").asText()).isEqualTo("fs.officer");
        assertThat(createdEntry.get("summary").asText()).contains("Created training session");
        String createdAuditId = createdEntry.get("id").asText();

        JsonNode undoSession = undo(createdAuditId);
        assertThat(undoSession.get("message").asText()).contains("removed");
        assertThat(undoSession.get("log").get("undone").asBoolean()).isTrue();
        mvc.perform(get("/api/sessions/" + sessionId).header("Authorization", "Bearer " + auth()))
                .andExpect(status().isNotFound());
        // The same entry can only be undone once.
        mvc.perform(post("/api/audit/" + createdAuditId + "/undo").header("Authorization", "Bearer " + auth()))
                .andExpect(status().isConflict());
        // Undo itself is recorded as an audit entry.
        JsonNode undoAudit = latestAudit("UNDO", null, "category=AUDIT");
        assertThat(undoAudit.path("details").path("undoneEntryId").asText()).isEqualTo(createdAuditId);
        // Already-undone entries remain in the log with undone=true and canUndo=false.
        JsonNode undoneEntry = latestAudit("SESSION_CREATED", sessionId, "category=SESSION");
        assertThat(undoneEntry.get("undone").asBoolean()).isTrue();
        assertThat(undoneEntry.get("canUndo").asBoolean()).isFalse();
        assertThat(undoneEntry.get("undoneBy").asText()).isEqualTo("fs.officer");

        // --- Whole-department attendance add, undo and session delete recovery ------------
        String session2 = createSession(typeId, "[]");
        JsonNode departments = getJson("/api/employees/departments");
        String department = "Operations";
        boolean hasOperations = false;
        for (JsonNode d : departments) {
            if ("Operations".equals(d.asText())) hasOperations = true;
        }
        if (!hasOperations) department = departments.get(0).asText();
        MvcResult deptResult = mvc.perform(get("/api/employees/by-department").param("department", department)
                        .header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk()).andReturn();
        JsonNode deptEmployees = read(deptResult);
        assertThat(deptEmployees.size()).isGreaterThan(0);
        StringBuilder empNos = new StringBuilder("[");
        for (int i = 0; i < deptEmployees.size(); i++) {
            if (i > 0) empNos.append(',');
            empNos.append('"').append(deptEmployees.get(i).get("empNo").asText()).append('"');
        }
        empNos.append(']');
        List<String> expectedEmpNos = new ArrayList<>();
        deptEmployees.forEach(e -> expectedEmpNos.add(e.get("empNo").asText()));

        JsonNode added = postJson("/api/sessions/" + session2 + "/attendance", "{\"empNos\":" + empNos + "}");
        assertThat(added.get("added").asInt()).isEqualTo(expectedEmpNos.size());
        assertThat(added.get("skipped").asInt()).isZero();
        assertThat(getJson("/api/sessions/" + session2).get("totalAttendees").asInt()).isEqualTo(expectedEmpNos.size());

        JsonNode addedEntry = latestAudit("ATTENDEES_ADDED", session2, "category=ATTENDANCE");
        undo(addedEntry.get("id").asText());
        assertThat(getJson("/api/sessions/" + session2).get("totalAttendees").asInt()).isZero();

        // Add a single attendee again, remove them and restore via audit undo.
        postJson("/api/sessions/" + session2 + "/attendance", "{\"empNos\":[\"" + expectedEmpNos.get(0) + "\"]}");
        JsonNode withAttendee = getJson("/api/sessions/" + session2);
        String attendanceId = withAttendee.get("attendees").get(0).get("id").asText();
        mvc.perform(delete("/api/sessions/" + session2 + "/attendance/" + attendanceId)
                        .header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk());
        assertThat(getJson("/api/sessions/" + session2).get("totalAttendees").asInt()).isZero();
        JsonNode removeEntry = latestAudit("ATTENDEE_REMOVED", session2, "category=ATTENDANCE");
        undo(removeEntry.get("id").asText());
        JsonNode restored = getJson("/api/sessions/" + session2);
        assertThat(restored.get("totalAttendees").asInt()).isEqualTo(1);
        assertThat(restored.get("attendees").get(0).get("empNo").asText()).isEqualTo(expectedEmpNos.get(0));

        // Assessment window toggle can be undone.
        mvc.perform(patch("/api/sessions/" + session2 + "/assessment-open")
                        .header("Authorization", "Bearer " + auth())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"open\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assessmentOpen").value(false));
        JsonNode closedEntry = latestAudit("ASSESSMENT_WINDOW_CLOSED", session2, "category=SESSION");
        undo(closedEntry.get("id").asText());
        assertThat(getJson("/api/sessions/" + session2).get("assessmentOpen").asBoolean()).isTrue();

        // Delete session then recover it (with its attendee) from the audit log.
        mvc.perform(delete("/api/sessions/" + session2).header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/sessions/" + session2).header("Authorization", "Bearer " + auth()))
                .andExpect(status().isNotFound());
        JsonNode deletedEntry = latestAudit("SESSION_DELETED", session2, "category=SESSION");
        JsonNode recovered = undo(deletedEntry.get("id").asText());
        assertThat(recovered.get("message").asText()).contains("recovered");
        JsonNode recoveredSession = getJson("/api/sessions/" + session2);
        assertThat(recoveredSession.get("totalAttendees").asInt()).isEqualTo(1);
        assertThat(recoveredSession.get("attendees").get(0).get("empNo").asText()).isEqualTo(expectedEmpNos.get(0));

        // --- Employee create and undo ------------------------------------------------------
        JsonNode employee = postJson("/api/employees", """
                {"empNo":"90000901","name":"Audit Test Employee","grade":"E3","designation":"Technician",
                 "department":"Operations","section":"Audit","gender":"Male","email":"audit.test@demo.hpcl.in",
                 "roName":"Test RO","roEmail":"ro@demo.hpcl.in"}""");
        String employeeId = employee.get("id").asText();
        assertThat(employee.get("empNo").asText()).isEqualTo("90000901");
        JsonNode empEntry = latestAudit("EMPLOYEE_CREATED", employeeId, "category=EMPLOYEE");
        undo(empEntry.get("id").asText());
        mvc.perform(get("/api/employees/90000901").header("Authorization", "Bearer " + auth()))
                .andExpect(status().isNotFound());
        // Search by number in the audit log finds the entry summary.
        JsonNode searchAudit = getJson("/api/audit?q=90000901&size=20");
        assertThat(searchAudit.get("totalElements").asInt()).isGreaterThanOrEqualTo(1);

        // --- Question create and undo ------------------------------------------------------
        JsonNode question = postJson("/api/questions", """
                {"trainingTypeId":"%s","questionText":"Audit temporary test question?",
                 "optionA":"Yes","optionB":"No","optionC":"Maybe","optionD":"Later","correctOption":"A"}
                """.formatted(secondTypeId));
        String questionId = question.get("id").asText();
        JsonNode questionEntry = latestAudit("QUESTION_CREATED", questionId, "category=QUESTION");
        undo(questionEntry.get("id").asText());
        JsonNode questions = getJson("/api/questions?trainingTypeId=" + secondTypeId);
        for (JsonNode q : questions) {
            assertThat(q.get("id").asText()).isNotEqualTo(questionId);
        }

        // --- Audit paging / filters ---------------------------------------------------------
        JsonNode paged = getJson("/api/audit?page=0&size=5");
        assertThat(paged.get("size").asInt()).isEqualTo(5);
        assertThat(paged.get("content").size()).isLessThanOrEqualTo(5);
        assertThat(paged.get("totalElements").asInt()).isGreaterThan(5);
        assertThat(paged.has("totalPages")).isTrue();
        JsonNode undoableOnly = getJson("/api/audit?undoable=true&size=100");
        for (JsonNode entry : undoableOnly.get("content")) {
            assertThat(entry.get("undoable").asBoolean()).isTrue();
        }
        // Audit endpoints require authentication.
        mvc.perform(get("/api/audit")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/audit/" + undoableOnly.get("content").get(0).get("id").asText() + "/undo"))
                .andExpect(status().isUnauthorized());
    }
}
