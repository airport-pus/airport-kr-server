package com.airportkr.domain.airport.service;

import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.airport.presentation.dto.AirportResponse;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

@Service
public class AirportService {

  public List<AirportResponse> getAirports() {
    return Arrays.stream(Airport.values())
        .map(AirportResponse::from)
        .toList();
  }
}
