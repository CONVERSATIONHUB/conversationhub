package com.example.conversationHub;

import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TempAdminLoginDiagnosticTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AccountService accountService;

    @Test
    void diagnoseAdminLogin() throws Exception {
        String phone = "+255799900011";
        String password = "StrongAdminPass123!";
        accountService.createUser("Temp Admin", phone, "temp.admin.diag@local", password,
                AccountType.MAIN_ADMIN, "MAIN_ADMIN", LanguageCode.EN, null, true);

        MvcResult loginPage = mockMvc.perform(get("/login")).andReturn();
        String html = loginPage.getResponse().getContentAsString();
        Matcher csrf = Pattern.compile("name=\"(_csrf)\"\\s+value=\"([^\"]+)\"").matcher(html);
        boolean hasCsrf = csrf.find();
        System.out.println("DIAG_LOGIN_HTML_STATUS=" + loginPage.getResponse().getStatus()
                + " HAS_CSRF_INPUT=" + hasCsrf + " HTML_LEN=" + html.length());
        if (!hasCsrf) {
            System.out.println("DIAG_LOGIN_HTML_SNIPPET=" + html.substring(0, Math.min(1200, html.length())));
            return;
        }
        String param = csrf.group(1);
        String token = csrf.group(2);
        MockHttpSession session = (MockHttpSession) loginPage.getRequest().getSession(false);

        MvcResult login = mockMvc.perform(post("/login")
                        .session(session)
                        .param(param, token)
                        .param("username", phone)
                        .param("password", password))
                .andReturn();
        System.out.println("DIAG_POST_LOGIN_STATUS=" + login.getResponse().getStatus()
                + " REDIRECT=" + login.getResponse().getRedirectedUrl()
                + " ERROR=" + login.getResponse().getErrorMessage());

        MockHttpSession authSession = (MockHttpSession) login.getRequest().getSession(false);
        MvcResult dashboard = mockMvc.perform(get("/dashboard").session(authSession)).andReturn();
        System.out.println("DIAG_DASHBOARD_STATUS=" + dashboard.getResponse().getStatus()
                + " REDIRECT=" + dashboard.getResponse().getRedirectedUrl());

        MvcResult admin = mockMvc.perform(get("/dashboard/admin").session(authSession)).andReturn();
        System.out.println("DIAG_ADMIN_STATUS=" + admin.getResponse().getStatus()
                + " REDIRECT=" + admin.getResponse().getRedirectedUrl()
                + " ERROR=" + admin.getResponse().getErrorMessage());
    }
}
