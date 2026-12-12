package com.tejas.financialplanner.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@org.springframework.context.annotation.Import(WebTestConfig.class)
@WebMvcTest(HomeController.class)
class HomeControllerTest {

    @Autowired
    private MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {"/tejas-financial-planner", "/tejas-financial-planner/", "/"})
    void servesHtmlHomePageWithoutTrailingSlashRedirects(String path) throws Exception {
        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("The API service is running.")))
                .andExpect(content().string(containsString("/tejas-financial-planner/apidocs/index.html")))
                .andExpect(content().string(containsString("/tejas-financial-planner/health")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/unknown", "/tejas-financial-planner/unknown"})
    void unknownPathsAreNotFound(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isNotFound());
    }
}
