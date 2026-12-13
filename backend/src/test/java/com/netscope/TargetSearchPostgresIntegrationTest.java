package com.netscope;

import com.netscope.model.*;
import com.netscope.repository.TargetRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import java.util.ArrayList;
import java.util.List;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Runs against the CI PostgreSQL service (never H2) when NETSCOPE_POSTGRES_TESTS=true. */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named="NETSCOPE_POSTGRES_TESTS", matches="true")
class TargetSearchPostgresIntegrationTest {
 @Autowired MockMvc mvc;
 @Autowired TargetRepository repository;
 private final List<java.util.UUID> created=new ArrayList<>();
 @DynamicPropertySource static void testProperties(DynamicPropertyRegistry registry){PostgresTestSupport.properties(registry);}
 @BeforeEach void seed(){created.add(save("it-google-alpha",TargetType.HTTP,TargetStatus.UNKNOWN));created.add(save("IT-GOOGLE-beta",TargetType.HTTP,TargetStatus.DOWN));created.add(save("unrelated-tcp",TargetType.TCP,TargetStatus.UNKNOWN));}
 private java.util.UUID save(String name,TargetType type,TargetStatus status){MonitoredTarget t=new MonitoredTarget();t.setName(name);t.setType(type);t.setUrl(type==TargetType.HTTP?"https://example.invalid/"+name:null);t.setHostname(type==TargetType.TCP?"example.invalid":null);t.setPort(type==TargetType.TCP?443:null);t.setHttpMethod("GET");t.setExpectedStatusMin(200);t.setExpectedStatusMax(399);t.setConnectionTimeoutMs(1000);t.setRequestTimeoutMs(2000);t.setIntervalSeconds(60);t.setEnabled(false);t.setCurrentStatus(status);return repository.saveAndFlush(t).getId();}
 @AfterEach void cleanup(){repository.deleteAllById(created);created.clear();}
 @Test @WithMockUser(roles="ADMIN") void getTargetsWithoutQueryWorksWithPostgres() throws Exception{mvc.perform(get("/api/targets")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));}
 @Test @WithMockUser(roles="ADMIN") void emptySearchQueryWorksWithPostgres() throws Exception{mvc.perform(get("/api/targets").queryParam("q","")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));}
 @Test @WithMockUser(roles="ADMIN") void filtersSearchCaseInsensitivelyAgainstPostgres() throws Exception{mvc.perform(get("/api/targets").queryParam("q","google")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));mvc.perform(get("/api/targets").queryParam("q","GoOgLe")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));}
 @Test @WithMockUser(roles="ADMIN") void combinesSearchTypeStatusAndPagination() throws Exception{mvc.perform(get("/api/targets").queryParam("q","GOOGLE").queryParam("type","HTTP").queryParam("status","DOWN").queryParam("page","0").queryParam("size","1")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content.length()").value(1)).andExpect(jsonPath("$.content[0].name").value("IT-GOOGLE-beta"));mvc.perform(get("/api/targets").queryParam("q","").queryParam("type","TCP").queryParam("status","UNKNOWN").queryParam("page","0").queryParam("size","1")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].name").value("unrelated-tcp"));}
}
