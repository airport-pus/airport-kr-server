package com.airportkr.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 공통 웹 동작(CORS, 404·405 오류 형식) 확인용. 테스트 전용 컨트롤러를 쓴다.
@WebMvcTest(value = WebConfigTest.PingController.class, properties = "spring.cors.allowed-origins=http://localhost:3000")
@Import({WebConfig.class, CorsProperties.class, WebConfigTest.PingController.class})
class WebConfigTest {

  @RestController
  static class PingController {
    @GetMapping("/api/ping")
    public String ping() {
      return "pong";
    }
  }

  @Autowired
  private MockMvc mockMvc;

  @Test
  void 없는_경로는_ErrorResponse_형식의_404() throws Exception {
    mockMvc.perform(get("/api/nowhere"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"))
        .andExpect(jsonPath("$.timestamp").exists());
  }

  @Test
  void 지원하지_않는_메서드는_ErrorResponse_형식의_405() throws Exception {
    mockMvc.perform(delete("/api/ping"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.errorCode").value("METHOD_NOT_ALLOWED"));
  }

  @Test
  void 허용한_출처만_CORS_허용하고_쿠키는_허용하지_않는다() throws Exception {
    mockMvc.perform(options("/api/ping")
            .header("Origin", "http://localhost:3000")
            .header("Access-Control-Request-Method", "GET"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
        .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));

    mockMvc.perform(options("/api/ping")
            .header("Origin", "http://evil.example")
            .header("Access-Control-Request-Method", "GET"))
        .andExpect(status().isForbidden());
  }
}
