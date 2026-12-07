package com.airportkr.common.client;

import com.airportkr.common.config.ApiProperties;
import com.airportkr.common.exception.ExternalApiException;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 공공데이터포털(apis.data.go.kr) 공통 호출 (docs/external-apis.md "공통 사항")
@Slf4j
@Component
@RequiredArgsConstructor
public class DataGoKrClient {

  // 한국공항공사 일부 API는 100을 넘기면 오류가 난다.
  public static final int MAX_PAGE_SIZE = 100;
  private static final int MAX_PAGES = 50;
  private static final Pattern XML_ERROR_MESSAGE = Pattern.compile("<(?:errMsg|returnAuthMsg|resultMsg)>([^<]*)</");
  // 실패한 요청은 이 시간 동안 다시 부르지 않고 같은 오류로 바로 실패한다 (장애 중 요청마다 타임아웃·재시도를 기다리지 않게)
  private static final Duration FAILURE_MEMORY = Duration.ofSeconds(30);

  private final RestClient dataGoKrRestClient;
  private final ApiProperties apiProperties;
  private final JsonMapper jsonMapper;
  private final Cache<String, ExternalApiException> recentFailures = Caffeine.newBuilder()
      .expireAfterWrite(FAILURE_MEMORY)
      .maximumSize(1_000)
      .build();

  public DataGoKrPage getPage(String path, Map<String, ?> params) {
    JsonNode body = call(path, params);
    List<JsonNode> items = extractItems(body);
    int totalCount = toInt(body.path("totalCount"), items.size());
    return new DataGoKrPage(body, items, totalCount);
  }

  // pageNo, numOfRows 는 여기서 채운다.
  public List<JsonNode> getAllItems(String path, Map<String, ?> params) {
    List<JsonNode> allItems = new ArrayList<>();
    for (int pageNo = 1; pageNo <= MAX_PAGES; pageNo++) {
      Map<String, Object> pageParams = new LinkedHashMap<>(params);
      pageParams.put("pageNo", pageNo);
      pageParams.put("numOfRows", MAX_PAGE_SIZE);

      DataGoKrPage page = getPage(path, pageParams);
      allItems.addAll(page.items());
      if (page.items().isEmpty() || allItems.size() >= page.totalCount()) {
        return allItems;
      }
    }
    log.warn("페이지 수 한도({})에 닿아 일부만 가져왔습니다: {}", MAX_PAGES, path);
    return allItems;
  }

  public <T> T convert(JsonNode node, Class<T> type) {
    return jsonMapper.treeToValue(node, type);
  }

  private JsonNode call(String path, Map<String, ?> params) {
    if (apiProperties.getServiceKey() == null || apiProperties.getServiceKey().isBlank()) {
      throw new ExternalApiException(path, "DATA_GO_KR_SERVICE_KEY 가 설정되지 않았습니다.");
    }
    // 키에는 인증키를 넣지 않는다 (경로 + 정렬한 파라미터)
    String failureKey = path + new TreeMap<String, Object>(params);
    ExternalApiException recentFailure = recentFailures.getIfPresent(failureKey);
    if (recentFailure != null) {
      throw recentFailure.recentFailure();
    }

    log.debug("data.go.kr 호출: {} {}", path, params);
    try {
      Response response = exchangeWithRetry(path, buildUri(path, params));
      return parseBody(path, response);
    } catch (ExternalApiException exception) {
      recentFailures.put(failureKey, exception);
      throw exception;
    }
  }

  // 인증키(디코딩 키)와 모든 값을 URL 인코딩한다. type 또는 _type(공휴일 API)이 없으면 type=json 을 붙인다.
  private URI buildUri(String path, Map<String, ?> params) {
    Map<String, Object> query = new LinkedHashMap<>();
    query.put("serviceKey", apiProperties.getServiceKey());
    query.putAll(params);
    if (!query.containsKey("type") && !query.containsKey("_type")) {
      query.put("type", "json");
    }

    StringJoiner joiner = new StringJoiner("&");
    query.forEach((key, value) -> {
      if (value != null) {
        joiner.add(encode(key) + "=" + encode(String.valueOf(value)));
      }
    });
    return URI.create(apiProperties.getBaseUrl() + path + "?" + joiner);
  }

  // 연결 실패, 5xx 는 한 번만 다시 시도한다.
  private Response exchangeWithRetry(String path, URI uri) {
    try {
      Response response = exchange(uri);
      if (response.status() >= 500) {
        log.info("data.go.kr {} 응답 {}, 한 번 다시 시도합니다.", path, response.status());
        response = exchange(uri);
      }
      return response;
    } catch (ResourceAccessException first) {
      log.info("data.go.kr {} 연결 실패({}), 한 번 다시 시도합니다.", path, first.getClass().getSimpleName());
      try {
        return exchange(uri);
      } catch (ResourceAccessException second) {
        String detail = rootCauseName(second);
        throw isTimeout(second) ? ExternalApiException.timeout(path, detail) : new ExternalApiException(path, detail);
      }
    }
  }

  private Response exchange(URI uri) {
    return dataGoKrRestClient.get()
        .uri(uri)
        .exchange((request, clientResponse) -> {
          String body = clientResponse.bodyTo(String.class);
          return new Response(clientResponse.getStatusCode().value(), body == null ? "" : body);
        });
  }

  // 게이트웨이 오류(OpenAPI_ServiceResponse), resultCode 오류, JSON 이 아닌 오류 본문을 예외로 바꾼다.
  private JsonNode parseBody(String path, Response response) {
    JsonNode root;
    try {
      root = jsonMapper.readTree(response.body());
    } catch (JacksonException e) {
      throw new ExternalApiException(path, "HTTP " + response.status() + " JSON 아님: " + errorMessageOf(response.body()));
    }

    JsonNode gatewayError = root.path("OpenAPI_ServiceResponse").path("cmmMsgHeader");
    if (!gatewayError.isMissingNode()) {
      throw new ExternalApiException(path, "HTTP " + response.status() + " " + gatewayError.path("errMsg").asString(""));
    }

    JsonNode header = root.path("response").path("header");
    String resultCode = header.path("resultCode").asString("");
    if (response.status() >= 400 || !"00".equals(resultCode)) {
      throw new ExternalApiException(path,
          "HTTP " + response.status() + " resultCode=" + resultCode + " " + header.path("resultMsg").asString(""));
    }
    return root.path("response").path("body");
  }

  // 목록 위치 차이: body.items.item[] (한국공항공사), body.items[] (인천), 항목 1개면 객체, 비었으면 빈 문자열
  static List<JsonNode> extractItems(JsonNode body) {
    JsonNode items = body.path("items");
    if (items.isObject()) {
      items = items.path("item");
    }

    List<JsonNode> result = new ArrayList<>();
    if (items.isArray()) {
      for (JsonNode item : items) {
        result.add(item);
      }
    } else if (items.isObject()) {
      result.add(items);
    }
    return result;
  }

  // 숫자 또는 숫자 문자열("305.0" 포함)
  static int toInt(JsonNode node, int defaultValue) {
    if (node.isNumber()) {
      return node.asInt();
    }
    String text = node.asString("").trim();
    if (text.isEmpty()) {
      return defaultValue;
    }
    try {
      return (int) Double.parseDouble(text);
    } catch (NumberFormatException e) {
      return defaultValue;
    }
  }

  private String errorMessageOf(String body) {
    Matcher matcher = XML_ERROR_MESSAGE.matcher(body);
    if (matcher.find()) {
      return matcher.group(1);
    }
    String oneLine = body.replaceAll("\\s+", " ").trim();
    return oneLine.length() > 200 ? oneLine.substring(0, 200) : oneLine;
  }

  private static boolean isTimeout(Throwable exception) {
    for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
      if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException) {
        return true;
      }
    }
    return false;
  }

  private static String rootCauseName(Throwable exception) {
    Throwable cause = exception;
    while (cause.getCause() != null && cause.getCause() != cause) {
      cause = cause.getCause();
    }
    return cause.getClass().getSimpleName();
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private record Response(int status, String body) {
  }
}
