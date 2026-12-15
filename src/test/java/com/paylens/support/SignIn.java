package com.paylens.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Signs a demo user in through the real login endpoint (profile dev). */
public final class SignIn {

    private SignIn() {}

    public static String bearer(MockMvc mvc, ObjectMapper json, String username) throws Exception {
        String body = json.writeValueAsString(Map.of("username", username, "password", "password"));
        String response =
                mvc.perform(
                                post("/api/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return "Bearer " + json.readTree(response).get("token").asText();
    }
}
