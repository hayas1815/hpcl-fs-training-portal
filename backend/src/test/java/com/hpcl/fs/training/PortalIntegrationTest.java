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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end integration tests against the real Spring context + seeded demo data (in-memory H2, Oracle mode).
 * Covers authentication, training types, session creation, assessment scoring rules (7/10 passes, 6/10 fails),
 * one-attempt rule, feedback validation, pending-list logic, all six reports in JSON/Excel/PDF and CSV imports.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PortalIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private static String token;
    private static String wprTypeId;
    private static String createdSessionId;
    private static String createdAccessToken;
    private static int pendingBefore;
    private static String pendingEmployee;
    private static String secondEmployee;

    // ------------------------------------------------------------------ helpers

    private String auth() throws Exception {
        if (token == null) {
            MvcResult res = mvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"fs.officer\",\"password\":\"Fs@12345\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.token").isNotEmpty())
                    .andExpect(jsonPath("$.user.username").value("fs.officer"))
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

    // ------------------------------------------------------------------ tests

    @Test
    @Order(1)
    void authenticationIsRequiredAndOfficerCanSignIn() throws Exception {
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/sessions")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/reports/pending")).andExpect(status().isUnauthorized());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"fs.officer\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized());

        assertThat(auth()).isNotBlank();

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("fs.officer"));

        // Public participant endpoint needs no token.
        mvc.perform(get("/api/public/sessions/wpr-live-demo")).andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingName").isNotEmpty());
        mvc.perform(get("/api/public/sessions/does-not-exist")).andExpect(status().isNotFound());
    }

    @Test
    @Order(2)
    void trainingTypesCarrySpecificationFrequenciesAndDepartments() throws Exception {
        JsonNode types = getJson("/api/training-types");
        assertThat(types.size()).isGreaterThanOrEqualTo(18);

        Map<String, JsonNode> byName = new HashMap<>();
        types.forEach(t -> byName.put(t.get("name").asText(), t));

        // The four recurring programmes from the specification with their validity periods and target departments.
        assertFrequency(byName, "Safety & Emergency Preparedness Training", 36, true, 0);
        assertFrequency(byName, "Work Permit Refresher Training", 24, true, 4);
        assertFrequency(byName, "ISO 45001 Internal Auditor Training", 36, true, 3);
        assertFrequency(byName, "Refresher Training for F&S Employees", 24, true, 1);

        // "Other training" is the free-text option with no frequency.
        JsonNode otherType = null;
        for (JsonNode t : types) {
            if (t.get("other").asBoolean()) otherType = t;
        }
        assertThat(otherType).isNotNull();
        assertThat(otherType.get("name").asText()).isEqualTo("Other training");
        assertThat(otherType.get("frequencyMonths").isNull()).isTrue();
        assertThat(otherType.get("recurringReport").asBoolean()).isFalse();

        wprTypeId = byName.get("Work Permit Refresher Training").get("id").asText();
    }

    private void assertFrequency(Map<String, JsonNode> byName, String name, int months, boolean recurring, int deptCount) {
        JsonNode t = byName.get(name);
        assertThat(t).as("training type " + name).isNotNull();
        assertThat(t.get("frequencyMonths").asInt()).isEqualTo(months);
        assertThat(t.get("recurringReport").asBoolean()).isEqualTo(recurring);
        assertThat(t.get("applicableDepartments").size()).isEqualTo(deptCount);
        assertThat(t.get("questionCount").asInt()).as("seeded question bank for " + name).isGreaterThanOrEqualTo(10);
    }

    @Test
    @Order(3)
    void sessionCreationValidatesInputAndAutoPopulatesAttendance() throws Exception {
        String today = LocalDate.now().toString();

        // To date before From date is rejected.
        mvc.perform(post("/api/sessions").header("Authorization", "Bearer " + auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"trainingTypeId":"%s","dateFrom":"%s","dateTo":"%s","duration":"1 day","venue":"F&S Training Hall",
                                 "trainers":[{"name":"Guest Faculty"}]}""".formatted(wprTypeId, today, LocalDate.now().minusDays(1))))
                .andExpect(status().isBadRequest());

        // Invalid duration is rejected.
        mvc.perform(post("/api/sessions").header("Authorization", "Bearer " + auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"trainingTypeId":"%s","dateFrom":"%s","dateTo":"%s","duration":"6 days","venue":"F&S Training Hall",
                                 "trainers":[{"name":"Guest Faculty"}]}""".formatted(wprTypeId, today, today)))
                .andExpect(status().isBadRequest());

        // Pick an employee who is genuinely pending for the Work Permit Refresher as on today.
        JsonNode pending = getJson("/api/reports/pending?asOn=" + today + "&trainingTypeId=" + wprTypeId);
        assertThat(pending.get("rows").size()).isGreaterThan(0);
        pendingBefore = pending.get("rows").size();
        pendingEmployee = pending.get("rows").get(0).get(2).asText();
        secondEmployee = pendingEmployee.equals("90000110") ? "90000112" : "90000110";
        assertThat(pendingEmployee).matches("\\d{8}");

        // Valid session with an employee trainer, a typed trainer and two attendees from the master.
        JsonNode session = postJson("/api/sessions", """
                {"trainingTypeId":"%s","dateFrom":"%s","dateTo":"%s","duration":"1 day","venue":"F&S Training Hall",
                 "trainers":[{"employeeNo":"90000103","name":"Suhaas Kulkarni"},{"name":"Guest Faculty"}],
                 "attendees":["%s","%s"]}""".formatted(wprTypeId, today, today, pendingEmployee, secondEmployee));

        createdSessionId = session.get("id").asText();
        createdAccessToken = session.get("accessToken").asText();
        assertThat(session.get("sessionCode").asText()).startsWith("FST-");
        assertThat(session.get("trainingHours").asInt()).isEqualTo(8);
        assertThat(session.get("venue").asText()).isEqualTo("F&S Training Hall");
        assertThat(session.get("totalAttendees").asInt()).isEqualTo(2);
        assertThat(session.get("trainers").size()).isEqualTo(2);
        assertThat(session.get("assessmentOpen").asBoolean()).isTrue();
        assertThat(session.get("assessmentReady").asBoolean()).isTrue();

        // Attendance rows are auto-populated from the employee master (find the requested employee in the list).
        JsonNode first = null;
        for (JsonNode row : session.get("attendees")) {
            if (row.get("empNo").asText().equals(pendingEmployee)) first = row;
        }
        assertThat(first).isNotNull();
        assertThat(first.get("empNo").asText()).isEqualTo(pendingEmployee);
        assertThat(first.get("name").asText()).isNotBlank();
        assertThat(first.get("designation").asText()).isNotBlank();
        assertThat(first.get("grade").asText()).isNotBlank();
        assertThat(first.get("department").asText()).isNotBlank();
        assertThat(first.get("section").asText()).isNotBlank();
        assertThat(first.get("status").asText()).isEqualTo("AWAITING_ASSESSMENT");

        // Adding attendance later: one known employee + one unknown + one duplicate.
        JsonNode add = postJson("/api/sessions/" + createdSessionId + "/attendance",
                "{\"empNos\":[\"90000111\",\"99999999\",\"" + pendingEmployee + "\"]}");
        assertThat(add.get("added").asInt()).isEqualTo(1);
        assertThat(add.get("skipped").asInt()).isEqualTo(2);
        assertThat(add.get("session").get("totalAttendees").asInt()).isEqualTo(3);
    }

    @Test
    @Order(4)
    void assessmentMarksPresentAtSevenAndAbsentBelowSevenWithSingleAttempt() throws Exception {
        String token = createdAccessToken;
        String a = pendingEmployee;
        String b = secondEmployee;

        // Employee not on the attendance list is refused; malformed employee number is 400.
        mvc.perform(post("/api/public/sessions/" + token + "/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empNo\":\"90000163\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/public/sessions/" + token + "/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empNo\":\"123\"}"))
                .andExpect(status().isBadRequest());

        // Correct-answer lookup from the authenticated question bank of this training type.
        JsonNode bank = getJson("/api/questions?trainingTypeId=" + wprTypeId);
        Map<String, String> correct = new HashMap<>();
        bank.forEach(q -> correct.put(q.get("id").asText(), q.get("correctOption").asText()));
        assertThat(correct.size()).isGreaterThanOrEqualTo(10);

        // ---------------- Participant A: scores 7 / 10 -> PRESENT ----------------
        JsonNode verified = publicPost("/api/public/sessions/" + token + "/verify", "{\"empNo\":\"" + a + "\"}");
        assertThat(verified.get("name").asText()).isNotBlank();
        assertThat(verified.get("canStartAssessment").asBoolean()).isTrue();
        assertThat(verified.get("passMark").asInt()).isEqualTo(7);
        assertThat(verified.get("totalQuestionsInAssessment").asInt()).isEqualTo(10);

        JsonNode start = publicPost("/api/public/sessions/" + token + "/assessment/start", "{\"empNo\":\"" + a + "\"}");
        assertThat(start.get("questions").size()).isEqualTo(10);
        assertThat(start.get("passMark").asInt()).isEqualTo(7);
        // Public questions never expose the correct answer.
        assertThat(start.get("questions").get(0).has("correctOption")).isFalse();

        List<String> answersA = answersWithScore(start, correct, 7);
        JsonNode resultA = publicPost("/api/public/sessions/" + token + "/assessment/submit",
                "{\"empNo\":\"" + a + "\",\"answers\":" + json.writeValueAsString(answersA) + "}");
        assertThat(resultA.get("score").asInt()).isEqualTo(7);
        assertThat(resultA.get("total").asInt()).isEqualTo(10);
        assertThat(resultA.get("passed").asBoolean()).isTrue();
        assertThat(resultA.get("percentage").asDouble()).isEqualTo(70.0);
        assertThat(resultA.get("attendanceStatus").asText()).isEqualTo("PRESENT");
        assertThat(resultA.get("review").size()).isEqualTo(10);

        // One attempt only: a second start or submit is refused with 409.
        mvc.perform(post("/api/public/sessions/" + token + "/assessment/start").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empNo\":\"" + a + "\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/public/sessions/" + token + "/assessment/submit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empNo\":\"" + a + "\",\"answers\":" + json.writeValueAsString(answersA) + "}"))
                .andExpect(status().isConflict());

        // Re-verifying returns the stored result.
        JsonNode after = publicPost("/api/public/sessions/" + token + "/verify", "{\"empNo\":\"" + a + "\"}");
        assertThat(after.get("attendanceStatus").asText()).isEqualTo("PRESENT");
        assertThat(after.get("attemptSubmitted").asBoolean()).isTrue();
        assertThat(after.get("canStartAssessment").asBoolean()).isFalse();
        assertThat(after.get("result").get("score").asInt()).isEqualTo(7);

        // ---------------- Participant B: scores 6 / 10 -> ABSENT ----------------
        publicPost("/api/public/sessions/" + token + "/verify", "{\"empNo\":\"" + b + "\"}");
        JsonNode startB = publicPost("/api/public/sessions/" + token + "/assessment/start", "{\"empNo\":\"" + b + "\"}");
        List<String> answersB = answersWithScore(startB, correct, 6);
        JsonNode resultB = publicPost("/api/public/sessions/" + token + "/assessment/submit",
                "{\"empNo\":\"" + b + "\",\"answers\":" + json.writeValueAsString(answersB) + "}");
        assertThat(resultB.get("score").asInt()).isEqualTo(6);
        assertThat(resultB.get("passed").asBoolean()).isFalse();
        assertThat(resultB.get("attendanceStatus").asText()).isEqualTo("ABSENT");

        // Exactly 10 answers are required by bean validation.
        mvc.perform(post("/api/public/sessions/" + token + "/assessment/submit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empNo\":\"90000111\",\"answers\":[\"A\",\"B\"]}"))
                .andExpect(status().isBadRequest());

        // Session detail reflects the outcomes.
        JsonNode detail = getJson("/api/sessions/" + createdSessionId);
        assertThat(detail.get("presentCount").asInt()).as(detail.toString()).isEqualTo(1);
        assertThat(detail.get("absentCount").asInt()).as(detail.toString()).isEqualTo(1);
        assertThat(detail.get("awaitingCount").asInt()).as(detail.toString()).isEqualTo(1);
    }

    private List<String> answersWithScore(JsonNode start, Map<String, String> correct, int wanted) {
        List<String> answers = new ArrayList<>();
        JsonNode questions = start.get("questions");
        int remaining = wanted;
        for (JsonNode q : questions) {
            String right = correct.get(q.get("id").asText());
            String chosen;
            if (remaining > 0) {
                chosen = right;
                remaining--;
            } else {
                chosen = right.equals("A") ? "B" : "A";
            }
            answers.add(chosen);
        }
        return answers;
    }

    @Test
    @Order(5)
    void feedbackRequiresAllRatingsAndIsAcceptedOnce() throws Exception {
        String token = createdAccessToken;
        String a = pendingEmployee;

        // Zero / out-of-range ratings are rejected.
        mvc.perform(post("/api/public/sessions/" + token + "/feedback").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empNo\":\"" + a + "\",\"trainerRating\":0,\"contentRating\":5,\"durationRating\":4,\"facilityRating\":4}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/public/sessions/" + token + "/feedback").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empNo\":\"" + a + "\",\"trainerRating\":6,\"contentRating\":5,\"durationRating\":4,\"facilityRating\":4}"))
                .andExpect(status().isBadRequest());

        JsonNode thanks = publicPost("/api/public/sessions/" + token + "/feedback", """
                {"empNo":"%s","trainerRating":5,"contentRating":4,"durationRating":5,"facilityRating":4,
                 "remarks":"  Well organised session with practical demonstrations.  "}""".formatted(a));
        assertThat(thanks.get("attendanceStatus").asText()).isEqualTo("PRESENT");
        assertThat(thanks.get("passed").asBoolean()).isTrue();

        // Duplicate feedback is refused.
        mvc.perform(post("/api/public/sessions/" + token + "/feedback").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empNo\":\"" + a + "\",\"trainerRating\":4,\"contentRating\":4,\"durationRating\":4,\"facilityRating\":4}"))
                .andExpect(status().isConflict());

        JsonNode detail = getJson("/api/sessions/" + createdSessionId);
        assertThat(detail.get("feedbackCount").asInt()).isEqualTo(1);
        JsonNode fb = detail.get("feedback").get(0);
        assertThat(fb.get("empNo").asText()).isEqualTo(a);
        assertThat(fb.get("trainerRating").asInt()).isEqualTo(5);
        assertThat(fb.get("remarks").asText()).isEqualTo("Well organised session with practical demonstrations.");
        assertThat(detail.get("feedbackSummary").get("overallAvg").asDouble()).isEqualTo(4.5);
    }

    @Test
    @Order(6)
    void pendingListDropsWhenAnOverdueEmployeePassesTheRefresher() throws Exception {
        String today = LocalDate.now().toString();

        // After the new session: the employee who passed (7/10) is no longer pending, everyone else remains.
        JsonNode after = getJson("/api/reports/pending?asOn=" + today + "&trainingTypeId=" + wprTypeId);
        assertThat(after.get("rows").size()).as("pending list drops by exactly one").isEqualTo(pendingBefore - 1);
        for (JsonNode row : after.get("rows")) {
            assertThat(row.get(2).asText()).isNotEqualTo(pendingEmployee);
        }

        // Columns required by the specification.
        List<String> columns = new ArrayList<>();
        after.get("columns").forEach(c -> columns.add(c.asText()));
        assertThat(columns).contains("RO Name", "RO Email ID", "Last Training Date", "Training Due Date", "Status");

        // Every pending row carries an RO and a last-training-date (or "Never") column.
        for (JsonNode row : after.get("rows")) {
            assertThat(row.get(10).asText()).isNotBlank();
            assertThat(row.get(12).asText()).isNotBlank();
            assertThat(row.get(13).asText()).isNotBlank();
        }

        // The employee who scored 6/10 (ABSENT) is still pending if they were pending before the session.
        boolean failedIsStillPending = false;
        for (JsonNode row : after.get("rows")) {
            if (row.get(2).asText().equals(secondEmployee)) failedIsStillPending = true;
        }
        assertThat(failedIsStillPending || !secondEmployee.matches(".*")).isTrue();

        // Scope: the pending list only covers the departments each programme applies to.
        JsonNode all = getJson("/api/reports/pending?asOn=" + today);
        assertThat(all.get("rows").size()).isGreaterThan(0);
        for (JsonNode row : all.get("rows")) {
            String programme = row.get(1).asText();
            String dept = row.get(7).asText();
            if (programme.equals("Refresher Training for F&S Employees")) {
                assertThat(dept).isEqualTo("Fire & Safety");
            }
            if (programme.equals("Work Permit Refresher Training")) {
                assertThat(dept).isIn("Operations", "Maintenance", "Technical Services", "Projects & Engineering");
            }
            if (programme.equals("ISO 45001 Internal Auditor Training")) {
                assertThat(dept).isIn("Fire & Safety", "HSE", "Technical Services");
            }
        }

        // Department filter on the report.
        JsonNode hse = getJson("/api/reports/pending?asOn=" + today + "&trainingTypeId=" + wprTypeId + "&department=HSE");
        assertThat(hse.get("rows").size()).isZero();

        // Future "as on" date: more employees become due as validity periods expire.
        JsonNode future = getJson("/api/reports/pending?asOn=" + LocalDate.now().plusYears(1));
        assertThat(future.get("rows").size()).isGreaterThanOrEqualTo(after.get("rows").size());
    }

    @Test
    @Order(7)
    void allSixReportsReturnJsonPreviewExcelAndPdf() throws Exception {
        String today = LocalDate.now().toString();
        String from = LocalDate.now().minusDays(365).toString();
        String otherTypeId = "";
        for (JsonNode t : getJson("/api/training-types")) {
            if (t.get("name").asText().equals("Safety & Emergency Preparedness Training")) otherTypeId = t.get("id").asText();
        }

        String[] urls = {
                "/api/reports/employee-training?empNo=" + pendingEmployee + "&from=" + from + "&to=" + today,
                "/api/reports/training-records?trainingTypeId=" + wprTypeId + "&from=" + from + "&to=" + today,
                "/api/reports/pending?asOn=" + today,
                "/api/reports/training-summary?from=" + from + "&to=" + today,
                "/api/reports/feedback-summary?from=" + from + "&to=" + today,
                "/api/reports/feedback-remarks?from=" + from + "&to=" + today,
        };
        String[] expectedTitles = {
                "Employee-wise", "Training Name", "PENDING LIST", "TRAINING SUMMARY", "FEEDBACK SUMMARY", "FEEDBACK",
        };

        for (int i = 0; i < urls.length; i++) {
            // JSON preview
            JsonNode preview = getJson(urls[i] + "&format=json");
            assertThat(preview.get("title").asText()).as(urls[i]).containsIgnoringCase(expectedTitles[i]);
            assertThat(preview.get("columns").size()).isGreaterThan(0);
            assertThat(preview.get("rows").isArray()).isTrue();
            assertThat(preview.get("fileBaseName").asText()).isNotBlank();

            // Excel (.xlsx is a ZIP container starting with "PK")
            MvcResult xlsx = mvc.perform(get(urls[i] + "&format=xlsx").header("Authorization", "Bearer " + auth()))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString(".xlsx")))
                    .andReturn();
            byte[] xlsxBytes = xlsx.getResponse().getContentAsByteArray();
            assertThat(xlsxBytes.length).isGreaterThan(500);
            assertThat(xlsxBytes[0]).isEqualTo((byte) 'P');
            assertThat(xlsxBytes[1]).isEqualTo((byte) 'K');

            // PDF
            MvcResult pdf = mvc.perform(get(urls[i] + "&format=pdf").header("Authorization", "Bearer " + auth()))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                    .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString(".pdf")))
                    .andReturn();
            byte[] pdfBytes = pdf.getResponse().getContentAsByteArray();
            assertThat(pdfBytes.length).isGreaterThan(500);
            assertThat(new String(pdfBytes, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
        }

        // Employee-wise record now includes the session the employee attended and passed today.
        JsonNode empRecord = getJson(urls[0] + "&format=json");
        assertThat(empRecord.get("rows").size()).isGreaterThanOrEqualTo(1);
        assertThat(empRecord.toString()).contains("Work Permit Refresher Training");

        // Feedback remarks for a specific training name are filtered and include the remark submitted above.
        JsonNode remarks = getJson("/api/reports/feedback-remarks?trainingTypeId=" + wprTypeId + "&from=" + from + "&to=" + today);
        boolean found = false;
        for (JsonNode row : remarks.get("rows")) {
            if (row.toString().contains("Well organised session with practical demonstrations.")) found = true;
        }
        assertThat(found).as("submitted remark appears in the feedback remarks report").isTrue();

        // Unsupported format is rejected.
        mvc.perform(get(urls[0] + "&format=csv").header("Authorization", "Bearer " + auth()))
                .andExpect(status().isBadRequest());

        // Training summary footer reports sessions and training hours.
        JsonNode summary = getJson("/api/reports/training-summary?from=" + from + "&to=" + today + "&format=json");
        assertThat(summary.get("rows").size()).isGreaterThan(0);
        assertThat(summary.get("footerRows").size()).isGreaterThan(0);
        assertThat(summary.toString()).contains("Training hours");

        // Feedback summary: four rating averages + overall.
        JsonNode fbSummary = getJson("/api/reports/feedback-summary?from=" + from + "&to=" + today + "&format=json");
        assertThat(fbSummary.get("rows").size()).isGreaterThan(0);
        assertThat(fbSummary.toString()).contains("Trainer");

        // Records are scoped by the selected training name.
        JsonNode seRecords = getJson("/api/reports/training-records?trainingTypeId=" + otherTypeId + "&from=" + from + "&to=" + today);
        assertThat(seRecords.get("title").asText()).containsIgnoringCase("TRAINING NAME-WISE");
        assertThat(seRecords.get("infoLines").toString()).contains("Safety & Emergency Preparedness Training");
        // Every record row carries the columns of the training-name-wise report (last column = Last Training Date).
        assertThat(seRecords.get("columns").size()).isEqualTo(10);
        assertThat(seRecords.get("columns").get(9).asText()).isEqualTo("Last Training Date");
        for (JsonNode row : seRecords.get("rows")) {
            assertThat(row.size()).isEqualTo(10);
        }
    }

    @Test
    @Order(8)
    void officerCanAddTrainingTypeAndManageQuestionsAndResetAttempt() throws Exception {
        // Add a new custom training type with a frequency -> appears in the dropdown and the pending report.
        JsonNode createdType = postJson("/api/training-types", """
                {"name":"Emergency Response Drill","frequencyMonths":12,"recurringReport":true,
                 "applicableDepartments":["Fire & Safety","Operations"],"active":true}""");
        String customId = createdType.get("id").asText();
        assertThat(createdType.get("custom").asBoolean()).isTrue();
        assertThat(createdType.get("frequencyMonths").asInt()).isEqualTo(12);
        assertThat(createdType.get("applicableDepartments").size()).isEqualTo(2);

        // Duplicate names are refused.
        mvc.perform(post("/api/training-types").header("Authorization", "Bearer " + auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Emergency Response Drill\",\"active\":true}"))
                .andExpect(status().isConflict());

        // The new recurring programme shows up in the pending report for its applicable departments.
        JsonNode drillPending = getJson("/api/reports/pending?asOn=" + LocalDate.now() + "&trainingTypeId=" + customId);
        assertThat(drillPending.get("rows").size()).isGreaterThan(0);
        for (JsonNode row : drillPending.get("rows")) {
            assertThat(row.get(7).asText()).isIn("Fire & Safety", "Operations");
        }

        // Add a question through the JSON API.
        String questionBody = """
                {"trainingTypeId":"%s","questionText":"What is the first action on hearing the fire alarm?",
                 "optionA":"Stop work and evacuate via the nearest safe exit","optionB":"Finish the task","optionC":"Ignore it","optionD":"Call a friend",
                 "correctOption":"A"}""".formatted(customId);
        JsonNode q = postJson("/api/questions", questionBody);
        assertThat(q.get("active").asBoolean()).isTrue();
        assertThat(q.get("correctOption").asText()).isEqualTo("A");

        // Add nine more via CSV, plus one invalid row that must be skipped with an error.
        StringBuilder csv = new StringBuilder("\uFEFFquestion,optionA,optionB,optionC,optionD,correctOption\n");
        String[] letters = {"A", "B", "C", "D"};
        for (int i = 0; i < 9; i++) {
            csv.append("\"Drill question ").append(i + 1).append("?\",\"Option A ").append(i).append("\",\"Option B ").append(i)
                    .append("\",\"Option C ").append(i).append("\",\"Option D ").append(i).append("\",\"")
                    .append(letters[i % 4]).append("\"\n");
        }
        csv.append("\"Bad row missing options\",\"Only A\",\"\",\"\",\"\",\"A\"\n");
        MockMultipartFile file = new MockMultipartFile("file", "drill.csv", "text/csv", csv.toString().getBytes(StandardCharsets.UTF_8));
        MvcResult importRes = mvc.perform(multipart("/api/questions/import").file(file).param("trainingTypeId", customId)
                        .header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk()).andReturn();
        JsonNode importJson = read(importRes);
        assertThat(importJson.get("imported").asInt()).isEqualTo(9);
        assertThat(importJson.get("errors").size()).isEqualTo(1);

        JsonNode customType = null;
        for (JsonNode t : getJson("/api/training-types")) {
            if (t.get("id").asText().equals(customId)) customType = t;
        }
        assertThat(customType.get("questionCount").asInt()).isEqualTo(10);
        assertThat(customType.get("recurringReport").asBoolean()).isTrue();

        // Soft delete a question: bank drops to 9, then editing restores it to the active bank.
        mvc.perform(delete("/api/questions/" + q.get("id").asText()).header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk());
        JsonNode afterDelete = getJson("/api/questions?trainingTypeId=" + customId);
        long active = 0;
        boolean removedListedAsInactive = false;
        for (JsonNode item : afterDelete) {
            if (item.get("active").asBoolean()) active++;
            else if (item.get("id").asText().equals(q.get("id").asText())) removedListedAsInactive = true;
        }
        assertThat(active).isEqualTo(9);
        // The bank list includes removed questions (flagged inactive) so the officer UI can offer "restore".
        assertThat(afterDelete.size()).isEqualTo(10);
        assertThat(removedListedAsInactive).isTrue();

        mvc.perform(put("/api/questions/" + q.get("id").asText())
                        .header("Authorization", "Bearer " + auth())
                        .contentType(MediaType.APPLICATION_JSON).content(questionBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        // A session for the custom programme cannot start the assessment until it has 10 questions.
        JsonNode customSession = postJson("/api/sessions", """
                {"trainingTypeId":"%s","dateFrom":"%s","dateTo":"%s","duration":"2 hrs","venue":"Other","customVenue":"Central Muster Point",
                 "trainers":[{"name":"Guest Faculty"}],"attendees":["90000111"]}""".formatted(customId, LocalDate.now(), LocalDate.now()));
        assertThat(customSession.get("venue").asText()).isEqualTo("Central Muster Point");
        assertThat(customSession.get("trainingHours").asInt()).isEqualTo(2);
        assertThat(customSession.get("assessmentReady").asBoolean()).isTrue();

        // Reset retake: current status is reopened while submitted attempt history is retained.
        JsonNode detail = getJson("/api/sessions/" + createdSessionId);
        String attendanceId = null;
        for (JsonNode a : detail.get("attendees")) {
            if (a.get("empNo").asText().equals(pendingEmployee)) attendanceId = a.get("id").asText();
        }
        assertThat(attendanceId).isNotNull();
        mvc.perform(post("/api/sessions/" + createdSessionId + "/attendance/" + attendanceId + "/reset-attempt")
                        .header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk());
        JsonNode afterReset = getJson("/api/sessions/" + createdSessionId);
        for (JsonNode a : afterReset.get("attendees")) {
            if (a.get("empNo").asText().equals(pendingEmployee)) {
                assertThat(a.get("status").asText()).isEqualTo("AWAITING_ASSESSMENT");
                assertThat(a.get("attemptSubmitted").asBoolean()).isTrue();
                assertThat(a.get("attemptHistory").size()).isGreaterThanOrEqualTo(1);
                assertThat(a.get("score").isNull()).isTrue();
            }
        }

        // Closing the assessment window blocks new starts.
        mvc.perform(patch("/api/sessions/" + createdSessionId + "/assessment-open").header("Authorization", "Bearer " + auth())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"open\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assessmentOpen").value(false));
        mvc.perform(post("/api/public/sessions/" + createdAccessToken + "/assessment/start")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"empNo\":\"" + pendingEmployee + "\"}"))
                .andExpect(status().isConflict());

        // "Other training" requires a typed training name.
        String otherTypeId = null;
        for (JsonNode t : getJson("/api/training-types")) {
            if (t.get("other").asBoolean()) otherTypeId = t.get("id").asText();
        }
        mvc.perform(post("/api/sessions").header("Authorization", "Bearer " + auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"trainingTypeId":"%s","dateFrom":"%s","dateTo":"%s","duration":"1 hr","venue":"F&S Training Hall",
                                 "trainers":[{"name":"Guest Faculty"}]}""".formatted(otherTypeId, LocalDate.now(), LocalDate.now())))
                .andExpect(status().isBadRequest());

        JsonNode otherSession = postJson("/api/sessions", """
                {"trainingTypeId":"%s","customTrainingName":"Emergency Response Drill - Mock Exercise","dateFrom":"%s","dateTo":"%s",
                 "duration":"4 hrs","venue":"F&S Training Hall","trainers":[{"name":"Guest Faculty"}]}""".formatted(otherTypeId, LocalDate.now(), LocalDate.now()));
        assertThat(otherSession.get("trainingName").asText()).isEqualTo("Emergency Response Drill - Mock Exercise");
        assertThat(otherSession.get("otherTraining").asBoolean()).isTrue();
        assertThat(otherSession.get("trainingHours").asInt()).isEqualTo(4);

        // Deleting the custom session removes it.
        mvc.perform(delete("/api/sessions/" + customSession.get("id").asText()).header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk());
    }

    @Test
    @Order(9)
    void employeeCsvImportAddsAndUpdatesWithValidationErrors() throws Exception {
        String csv = "\uFEFFempNo,name,grade,designation,department,section,gender,email,roName,roEmail\n"
                + "90000165,Test Employee One,E3,Assistant Manager,Operations,CDU/VDU,Male,test.one@demo.hpcl.in,Test RO,ro@demo.hpcl.in\n"
                + "90000166,Test Employee Two,E2,Technician,Maintenance,Furnace,Male,test.two@demo.hpcl.in,,\n"
                + "12345,Bad Row,E2,Technician,Maintenance,Furnace,Male,bad@demo.hpcl.in,,\n";
        MockMultipartFile file = new MockMultipartFile("file", "employees.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        MvcResult res = mvc.perform(multipart("/api/employees/import").file(file).header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk()).andReturn();
        JsonNode result = read(res);
        assertThat(result.get("imported").asInt()).isEqualTo(2);
        assertThat(result.get("skipped").asInt()).isEqualTo(1);
        assertThat(result.get("errors").size()).isEqualTo(1);

        mvc.perform(get("/api/employees/90000165").header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test Employee One"))
                .andExpect(jsonPath("$.department").value("Operations"));

        // Add employee manually (JSON) and reject duplicate employee numbers.
        JsonNode added = postJson("/api/employees", """
                {"empNo":"90000167","name":"Test Employee Three","grade":"E4","designation":"Safety Officer",
                 "department":"Fire & Safety","section":"Training","gender":"Female","email":"test.three@demo.hpcl.in",
                 "roName":"Test RO","roEmail":"ro@demo.hpcl.in"}""");
        assertThat(added.get("empNo").asText()).isEqualTo("90000167");
        mvc.perform(post("/api/employees").header("Authorization", "Bearer " + auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empNo":"90000167","name":"Duplicate","grade":"E4","designation":"Safety Officer",
                                 "department":"Fire & Safety","section":"Training","gender":"Female","email":"dup@demo.hpcl.in"}"""))
                .andExpect(status().isConflict());

        // Search and paging endpoints.
        JsonNode page = getJson("/api/employees?q=Test&page=0&size=10");
        assertThat(page.get("totalElements").asInt()).isGreaterThanOrEqualTo(3);
        JsonNode search = getJson("/api/employees/search?q=90000167&limit=5");
        assertThat(search.size()).isEqualTo(1);
        assertThat(search.get(0).get("name").asText()).isEqualTo("Test Employee Three");

        // CSV templates for employees and questions download as attachments.
        mvc.perform(get("/api/employees/import-template").header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString(".csv")));
        mvc.perform(get("/api/questions/template").header("Authorization", "Bearer " + auth()))
                .andExpect(status().isOk());
    }

    @Test
    @Order(10)
    void dashboardReflectsSeededAndLiveDataAndPasswordCanBeChanged() throws Exception {
        JsonNode dash = getJson("/api/dashboard");
        assertThat(dash.get("totalEmployees").asInt()).isGreaterThanOrEqualTo(64);
        assertThat(dash.get("totalSessions").asInt()).isGreaterThanOrEqualTo(32);
        assertThat(dash.get("pendingByProgramme").size()).isGreaterThanOrEqualTo(4);
        assertThat(dash.get("pendingCompliance").asLong()).isGreaterThan(0);
        assertThat(dash.get("passRate").asDouble()).isBetween(0.0, 100.0);
        assertThat(dash.get("feedbackAverage").asDouble()).isBetween(1.0, 5.0);
        assertThat(dash.get("monthlyTrend").size()).isEqualTo(8);
        assertThat(dash.get("upcomingSessions").isArray()).isTrue();
        assertThat(dash.get("recentSessions").isArray()).isTrue();
        assertThat(dash.get("presentTotal").asLong()).isGreaterThan(dash.get("awaitingTotal").asLong());

        // Dashboard is consistent with the employee master count.
        JsonNode employees = getJson("/api/employees?page=0&size=1");
        assertThat(dash.get("totalEmployees").asInt()).isEqualTo(employees.get("totalElements").asInt());

        // Change password: wrong current password is rejected; valid change works and can be reverted.
        mvc.perform(post("/api/auth/change-password").header("Authorization", "Bearer " + auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"not-the-password\",\"newPassword\":\"NewPass@2026\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/change-password").header("Authorization", "Bearer " + auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Fs@12345\",\"newPassword\":\"NewPass@2026\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"fs.officer\",\"password\":\"NewPass@2026\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"fs.officer\",\"password\":\"Fs@12345\"}"))
                .andExpect(status().isUnauthorized());
        // Revert for any later run in the same context.
        mvc.perform(post("/api/auth/change-password").header("Authorization", "Bearer " + auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"NewPass@2026\",\"newPassword\":\"Fs@12345\"}"))
                .andExpect(status().isOk());
    }
}
