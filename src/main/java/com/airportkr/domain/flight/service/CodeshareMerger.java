package com.airportkr.domain.flight.service;

import com.airportkr.domain.flight.domain.Flight;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// 코드쉐어 묶기 (docs/external-apis.md 1-5). 키는 Flight.key() 형식(편명@예정시각).
public class CodeshareMerger {

  private CodeshareMerger() {
  }

  public static List<Flight> merge(List<Flight> flights, Map<String, String> slaveKeyToMasterKey) {
    Set<String> flightKeys = flights.stream()
        .map(Flight::key)
        .collect(Collectors.toSet());

    // 마스터 키별로 붙일 슬레이브 편명 (입력 순서 유지)
    Map<String, List<String>> codesharesByMaster = new LinkedHashMap<>();
    for (Flight flight : flights) {
      String masterKey = slaveKeyToMasterKey.get(flight.key());
      if (masterKey != null && flightKeys.contains(masterKey)) {
        codesharesByMaster.computeIfAbsent(masterKey, key -> new ArrayList<>()).add(flight.flightNumber());
      }
    }

    List<Flight> merged = new ArrayList<>();
    for (Flight flight : flights) {
      String masterKey = slaveKeyToMasterKey.get(flight.key());
      boolean mergedIntoMaster = masterKey != null && flightKeys.contains(masterKey);
      if (mergedIntoMaster) {
        continue;
      }
      List<String> codeshares = codesharesByMaster.get(flight.key());
      merged.add(codeshares == null ? flight : flight.withCodeshares(codeshares));
    }
    // 캐시에 저장되어 여러 요청이 공유하므로 수정할 수 없게 돌려준다
    return List.copyOf(merged);
  }
}
