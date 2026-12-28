package com.hpcl.fs.training.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Forwards client-side routes of the React single-page app to index.html so that
 * refreshing or opening a deep link (for example /participant/wpr-live-demo) works
 * when the frontend is served from the Spring Boot jar.
 */
@Controller
public class SpaController {

    @GetMapping({
            "/",
            "/login",
            "/dashboard",
            "/trainings",
            "/trainings/new",
            "/trainings/{id}",
            "/trainings/{id}/edit",
            "/question-bank",
            "/employees",
            "/training-types",
            "/reports",
            "/audit",
            "/reset-password",
            "/settings",
            "/participant/{token}"
    })
    public String forward() {
        return "forward:/index.html";
    }
}
