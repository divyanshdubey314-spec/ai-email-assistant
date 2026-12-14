package com.example.aiemailassistant.controller;

import com.example.aiemailassistant.config.SecurityConfig;
import com.example.aiemailassistant.security.OAuth2LoginSuccessHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(HomeController.class)
@Import(SecurityConfig.class)
class HomeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private OAuth2LoginSuccessHandler oauth2LoginSuccessHandler;

    @Test
    void homePageLoadsWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"));
    }

    @Test
    void healthEndpointReturnsUp() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void googleOAuthAuthorizationRequestsOfflineAccessAndMinimumScopes() throws Exception {
        mockMvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("access_type=offline")))
                .andExpect(header().string("Location", containsString("prompt=consent")))
                .andExpect(header().string("Location", containsString("gmail.readonly")))
                .andExpect(header().string("Location", containsString("gmail.compose")))
                .andExpect(header().string("Location", containsString("calendar.freebusy")))
                .andExpect(header().string("Location", containsString("calendar.events")))
                .andExpect(header().string("Location", containsString("/login/oauth2/code/google")));
    }
}
