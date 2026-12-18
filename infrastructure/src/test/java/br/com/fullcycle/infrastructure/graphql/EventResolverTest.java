package br.com.fullcycle.infrastructure.graphql;

import br.com.fullcycle.domain.event.EventId;
import br.com.fullcycle.domain.event.EventRepository;
import br.com.fullcycle.domain.partner.Partner;
import br.com.fullcycle.domain.partner.PartnerRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@SpringBootTest
class EventResolverTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private PartnerRepository partnerRepository;

    @Autowired
    private EventRepository eventRepository;

    @Test
    void testCreateGetAndCancelEvent() throws Exception {
        // given: create an event via the existing GraphQL mutation (regression).
        eventRepository.deleteAll();
        partnerRepository.deleteAll();
        final var partner = partnerRepository.create(Partner.newPartner("Disney", "41.536.538/0001-00", "disney@gmail.com"));

        final var result = graphql("""
                mutation($input: EventInput) {
                    createEvent(input: $input) { id name date totalSpots status }
                }
                """, Map.of("input", Map.of("name", "Disney on Ice", "date", "2021-01-01",
                "totalSpots", 100, "partnerId", partner.partnerId().value())))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.createEvent.name").value("Disney on Ice"))
                .andReturn();
        final var id = mapper.readTree(result.getResponse().getContentAsString()).path("data").path("createEvent").path("id").asText();

        // when / then
        final var query = "query($id: ID!) { eventOfId(id: $id) { id name date totalSpots status } }";
        final var mutation = "mutation($id: ID!) { cancelEvent(id: $id) { id status } }";
        final var variables = Map.<String, Object>of("id", id);

        graphql(query, variables)
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.eventOfId.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.eventOfId.totalSpots").value(100));

        graphql(mutation, variables)
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.cancelEvent.id").value(id))
                .andExpect(jsonPath("$.data.cancelEvent.status").value("CANCELLED"));

        graphql(query, variables)
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.eventOfId.status").value("CANCELLED"));

        graphql(mutation, variables)
                .andExpect(jsonPath("$.errors").isArray());

        graphql(query, Map.of("id", EventId.unique().value()))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.eventOfId").value(org.hamcrest.Matchers.nullValue()));
    }

    private ResultActions graphql(final String query, final Map<String, ?> variables) throws Exception {
        final var pending = mvc.perform(post("/graphql").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("query", query, "variables", variables))))
                .andExpect(request().asyncStarted())
                .andReturn();

        return mvc.perform(asyncDispatch(pending))
                .andExpect(status().isOk());
    }
}
