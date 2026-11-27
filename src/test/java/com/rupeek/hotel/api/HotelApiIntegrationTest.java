package com.rupeek.hotel.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Exercises the public HTTP contract across onboarding, booking, payment and cancellation. */
@SpringBootTest
@AutoConfigureMockMvc
class HotelApiIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void ownerCanOnboardPropertyBookPayAndCancelThroughRestApi() throws Exception {
        String ownerRequest = """
                {
                  "name": "Integration Owner",
                  "properties": [{
                    "name": "Integration Hotel",
                    "city": "Bengaluru",
                    "locality": "Indiranagar",
                    "starRating": 4,
                    "amenities": ["WIFI"],
                    "roomTypes": [{
                      "code": "DELUXE", "name": "Deluxe", "capacity": 2,
                      "inventory": 2, "pricePerNight": 1500
                    }]
                  }]
                }
                """;

        MvcResult ownerResult = mockMvc.perform(post("/api/owners")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ownerRequest))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode owner = objectMapper.readTree(ownerResult.getResponse().getContentAsString());
        String propertyId = owner.path("propertyIds").get(0).asText();
        assertNotNull(propertyId);

        mockMvc.perform(get("/api/properties/{id}", propertyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Integration Hotel"));

        String bookingRequest = """
                {
                  "propertyId": "%s", "roomTypeCode": "DELUXE", "guestName": "API Guest",
                  "checkIn": "2030-01-10", "checkOut": "2030-01-12", "guests": 2, "rooms": 1
                }
                """.formatted(propertyId);

        MvcResult bookingResult = mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.totalAmount").value(3000))
                .andReturn();

        String bookingId = objectMapper.readTree(bookingResult.getResponse().getContentAsString())
                .path("id").asText();

        mockMvc.perform(get("/api/properties/{id}/availability", propertyId)
                        .param("roomTypeCode", "DELUXE")
                        .param("checkIn", "2030-01-10")
                        .param("checkOut", "2030-01-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableRooms").value(1));

        mockMvc.perform(post("/api/bookings/{id}/payments", bookingId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"UPI\",\"idempotencyKey\":\"integration-payment-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mockMvc.perform(post("/api/bookings/{id}/cancellation", bookingId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refundSuccessful").value(true))
                .andExpect(jsonPath("$.refundAmount").value(3000));

        mockMvc.perform(get("/api/properties/{id}/availability", propertyId)
                        .param("roomTypeCode", "DELUXE")
                        .param("checkIn", "2030-01-10")
                        .param("checkOut", "2030-01-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableRooms").value(2));
    }

    @Test
    void invalidBookingPayloadIsRejectedByBeanValidation() throws Exception {
        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"propertyId\":\"\",\"roomTypeCode\":\"D\",\"guestName\":\"\","
                                + "\"checkIn\":null,\"checkOut\":null,\"guests\":0,\"rooms\":0}"))
                .andExpect(status().isBadRequest());
    }
}
