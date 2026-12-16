package com.paylens.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Short calls for API tests: a bearer, a method, a path and an optional JSON body. */
public record Api(MockMvc mvc, ObjectMapper json) {

    public String bearer(String username) throws Exception {
        return SignIn.bearer(mvc, json, username);
    }

    public ResultActions get(String bearer, String path) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get(path).header("Authorization", bearer));
    }

    public ResultActions post(String bearer, String path, Object body) throws Exception {
        return send(MockMvcRequestBuilders.post(path), bearer, body);
    }

    public ResultActions put(String bearer, String path, Object body) throws Exception {
        return send(MockMvcRequestBuilders.put(path), bearer, body);
    }

    public ResultActions delete(String bearer, String path) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.delete(path).header("Authorization", bearer));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String bearer, Object body)
            throws Exception {
        request.header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON);
        return mvc.perform(body == null ? request : request.content(json.writeValueAsString(body)));
    }
}
