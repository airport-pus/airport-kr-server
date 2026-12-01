package com.airportkr.domain.airport.presentation;

import com.airportkr.common.config.CorsProperties;
import com.airportkr.common.config.WebConfig;
import com.airportkr.domain.airport.service.AirportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value = AirportController.class, properties = "spring.cors.allowed-origins=http://localhost:3000")
@Import({AirportService.class, WebConfig.class, CorsProperties.class})
class AirportControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Test
  void 지원_공항_4개를_돌려준다() throws Exception {
    mockMvc.perform(get("/api/airports"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(4))
        .andExpect(jsonPath("$[1].code").value("PUS"))
        .andExpect(jsonPath("$[1].name").value("김해국제공항"))
        .andExpect(jsonPath("$[3].terminals[1]").value("T2"));
  }

  @Test
  void 없는_경로는_ErrorResponse_형식의_404() throws Exception {
    mockMvc.perform(get("/api/nowhere"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"))
        .andExpect(jsonPath("$.timestamp").exists());
  }

  @Test
  void 지원하지_않는_메서드는_ErrorResponse_형식의_405() throws Exception {
    mockMvc.perform(delete("/api/airports"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.errorCode").value("METHOD_NOT_ALLOWED"));
  }

  @Test
  void 허용한_출처만_CORS_허용하고_쿠키는_허용하지_않는다() throws Exception {
    mockMvc.perform(options("/api/airports")
            .header("Origin", "http://localhost:3000")
            .header("Access-Control-Request-Method", "GET"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
        .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));

    mockMvc.perform(options("/api/airports")
            .header("Origin", "http://evil.example")
            .header("Access-Control-Request-Method", "GET"))
        .andExpect(status().isForbidden());
  }
}
