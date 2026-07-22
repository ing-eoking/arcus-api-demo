package com.jam2in.demo.web;

import com.jam2in.demo.client.ArcusClientConfig;
import com.jam2in.demo.client.ArcusClientRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ClientViewController.class)
@Import(ClientViewControllerTest.StubRegistryConfig.class)
class ClientViewControllerTest {

    @TestConfiguration
    static class StubRegistryConfig {
        @Bean
        ArcusClientRegistry arcusClientRegistry() {
            ArcusClientRegistry registry = new ArcusClientRegistry(config -> null);
            ArcusClientConfig config = new ArcusClientConfig();
            config.setName("test-1");
            config.setZkAddress("127.0.0.1:2181");
            config.setServiceCode("test");
            config.setUsername("user");
            config.setPassword("pass");
            config.setFrontCacheEnabled(true);
            registry.create(config); // -> id "test-1" (name is the id)
            return registry;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void listPageRendersCreateFormAndClientCard() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("클라이언트 풀 생성")))
                .andExpect(content().string(containsString("test-1")));
    }

    @Test
    void detailPageRendersAllCategoryFragments() throws Exception {
        mockMvc.perform(get("/clients/test-1"))
                .andExpect(status().isOk())
                // one op per category proves each fragment renders
                .andExpect(content().string(containsString("data-op=\"asyncGetAndTouch\"")))
                .andExpect(content().string(containsString("data-op=\"asyncLopCreate\"")))
                .andExpect(content().string(containsString("data-op=\"asyncSopExist\"")))
                .andExpect(content().string(containsString("data-op=\"asyncMopUpdate\"")))
                .andExpect(content().string(containsString("data-op=\"asyncBopUpsert\"")))
                .andExpect(content().string(containsString("data-op=\"flush\"")))
                // load-data generator tab
                .andExpect(content().string(containsString("data-tab=\"loadgen\"")))
                .andExpect(content().string(containsString("id=\"lg-start\"")))
                // front cache is no longer a tab
                .andExpect(content().string(not(containsString("data-tab=\"fc\""))));
    }

    @Test
    void detailPageShowsFrontCachePanelWhenEnabled() throws Exception {
        mockMvc.perform(get("/clients/test-1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"panel fc-panel\"")))
                .andExpect(content().string(containsString("id=\"fc-boxes\"")))
                .andExpect(content().string(containsString("js/front-cache.js")));
    }

    @Test
    void detailPageWiresValueBuilder() throws Exception {
        mockMvc.perform(get("/clients/test-1"))
                .andExpect(status().isOk())
                // value inputs are replaced by the typed value-builder placeholder + script
                .andExpect(content().string(containsString("class=\"value-field\"")))
                .andExpect(content().string(containsString("class=\"value-type-field\"")))
                .andExpect(content().string(containsString("js/value-builder.js")))
                .andExpect(content().string(not(containsString("name=\"value\""))));
    }

    @Test
    void unknownClientRedirectsToList() throws Exception {
        mockMvc.perform(get("/clients/nope-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }
}
