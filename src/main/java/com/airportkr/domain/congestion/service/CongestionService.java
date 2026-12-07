package com.airportkr.domain.congestion.service;

import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.airport.domain.Operator;
import com.airportkr.domain.congestion.presentation.dto.CongestionResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class CongestionService {

  private final KacCongestionService kacCongestionService;
  private final IiacCongestionService iiacCongestionService;

  public CongestionResponse getCongestion(String airportCode) {
    Airport airport = Airport.fromCode(airportCode);
    if (airport.getOperator() == Operator.IIAC) {
      return iiacCongestionService.getCongestion();
    }
    return KacCongestionService.toResponse(airport, kacCongestionService.getAllAirports(), LocalDateTime.now());
  }
}
