package br.com.fullcycle.application.usecases;

import br.com.fullcycle.IntegrationTest;
import br.com.fullcycle.application.event.CancelEventUseCase;
import br.com.fullcycle.application.event.GetEventByIdUseCase;
import br.com.fullcycle.domain.customer.CustomerId;
import br.com.fullcycle.domain.event.Event;
import br.com.fullcycle.domain.event.EventId;
import br.com.fullcycle.domain.event.EventStatus;
import br.com.fullcycle.domain.event.EventRepository;
import br.com.fullcycle.domain.event.ticket.Ticket;
import br.com.fullcycle.domain.event.ticket.TicketId;
import br.com.fullcycle.domain.event.ticket.TicketRepository;
import br.com.fullcycle.domain.event.ticket.TicketStatus;
import br.com.fullcycle.domain.exceptions.ValidationException;
import br.com.fullcycle.domain.partner.Partner;
import br.com.fullcycle.infrastructure.jpa.repositories.OutboxJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.util.stream.StreamSupport;

class CancelEventUseCaseIT extends IntegrationTest {

    @Autowired
    private CancelEventUseCase cancelEventUseCase;

    @Autowired
    private GetEventByIdUseCase getEventByIdUseCase;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private OutboxJpaRepository outboxJpaRepository;

    @Autowired
    private ObjectMapper mapper;

    @Test
    @DisplayName("Deve cancelar o evento e os ingressos pelo fluxo real outbox, relay e fila")
    void testCancellationThroughOutboxAndQueue() throws Exception {
        // given
        final var partner = Partner.newPartner("Disney", "41.536.538/0001-00", "disney@gmail.com");
        final var event = eventRepository.create(Event.newEvent("Disney on Ice", "2021-01-01", 10, partner));
        final var eventId = event.eventId();
        final var input = new GetEventByIdUseCase.Input(eventId.value());
        Assertions.assertEquals("ACTIVE", getEventByIdUseCase.execute(input).orElseThrow().status());

        // Exercise the existing reservation event route as well.
        event.reserveTicket(CustomerId.unique());
        eventRepository.update(event);
        awaitCondition(() -> ticketRepository.ticketsByEventId(eventId).size() == 1);
        final var pending = ticketRepository.ticketsByEventId(eventId).get(0);
        Assertions.assertEquals(TicketStatus.PENDING, pending.status());

        final var paid = ticketRepository.create(new Ticket(TicketId.unique(), CustomerId.unique(), eventId,
                TicketStatus.PAID, Instant.now(), Instant.now()));
        final var other = ticketRepository.create(Ticket.newTicket(CustomerId.unique(), EventId.unique()));
        Assertions.assertEquals(2, ticketRepository.ticketsByEventId(eventId).size());
        Assertions.assertEquals(1, ticketRepository.ticketsByEventId(other.eventId()).size());
        Assertions.assertTrue(ticketRepository.ticketsByEventId(EventId.unique()).isEmpty());

        // when: the command persists EventCancelled and the scheduled relay publishes it.
        final var output = cancelEventUseCase.execute(new CancelEventUseCase.Input(eventId.value()));

        // then: independent reads from H2, without invoking the cascade use case directly.
        Assertions.assertEquals("CANCELLED", output.status());
        final var saved = eventRepository.eventOfId(eventId).orElseThrow();
        Assertions.assertEquals(EventStatus.CANCELLED, saved.status());
        Assertions.assertTrue(saved.allDomainEvents().isEmpty());
        Assertions.assertEquals(1, saved.allTickets().size());
        Assertions.assertEquals("CANCELLED", getEventByIdUseCase.execute(input).orElseThrow().status());
        Assertions.assertEquals("Event is cancelled", Assertions.assertThrows(ValidationException.class,
                () -> saved.reserveTicket(CustomerId.unique())).getMessage());

        final var message = StreamSupport.stream(outboxJpaRepository.findAll().spliterator(), false)
                .filter(row -> row.content().contains("event.cancelled") && row.content().contains(eventId.value()))
                .findFirst().orElseThrow();
        var json = mapper.readTree(message.content());
        while (json.isTextual()) {
            json = mapper.readTree(json.asText());
        }
        Assertions.assertEquals("event.cancelled", json.path("type").asText());
        Assertions.assertEquals(eventId.value(), json.path("eventId").asText());

        awaitCondition(() -> {
            final var tickets = ticketRepository.ticketsByEventId(eventId);
            return tickets.size() == 2 && tickets.stream().allMatch(ticket -> ticket.status() == TicketStatus.CANCELLED);
        });
        awaitCondition(() -> outboxJpaRepository.findById(message.id()).orElseThrow().published());

        Assertions.assertEquals(TicketStatus.CANCELLED, ticketRepository.ticketOfId(pending.ticketId()).orElseThrow().status());
        Assertions.assertEquals(TicketStatus.CANCELLED, ticketRepository.ticketOfId(paid.ticketId()).orElseThrow().status());
        Assertions.assertEquals(TicketStatus.PENDING, ticketRepository.ticketOfId(other.ticketId()).orElseThrow().status());
    }

    private void awaitCondition(final java.util.function.BooleanSupplier condition) throws InterruptedException {
        final long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        Assertions.assertTrue(condition.getAsBoolean(), "O fluxo assíncrono não terminou dentro do tempo esperado");
    }
}
