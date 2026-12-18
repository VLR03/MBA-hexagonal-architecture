package br.com.fullcycle.application.ticket;

import br.com.fullcycle.application.repository.InMemoryTicketRepository;
import br.com.fullcycle.domain.customer.CustomerId;
import br.com.fullcycle.domain.event.EventId;
import br.com.fullcycle.domain.event.ticket.Ticket;
import br.com.fullcycle.domain.event.ticket.TicketId;
import br.com.fullcycle.domain.event.ticket.TicketStatus;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

class CancelEventTicketsUseCaseTest {

    @Test
    @DisplayName("Deve cancelar todos os ingressos do evento sem alterar outros eventos")
    void testCancelTickets() {
        // given
        final var repository = new InMemoryTicketRepository();
        final var eventId = EventId.unique();
        final var otherEventId = EventId.unique();
        final var paid = repository.create(new Ticket(TicketId.unique(), CustomerId.unique(), eventId,
                TicketStatus.PAID, Instant.now(), Instant.now()));
        final var pending = repository.create(Ticket.newTicket(CustomerId.unique(), eventId));
        final var processing = repository.create(new Ticket(TicketId.unique(), CustomerId.unique(), eventId,
                TicketStatus.PROCESSING, null, Instant.now()));
        final var alreadyCancelled = Ticket.newTicket(CustomerId.unique(), eventId);
        alreadyCancelled.cancel();
        repository.create(alreadyCancelled);
        final var other = repository.create(Ticket.newTicket(CustomerId.unique(), otherEventId));
        final var useCase = new CancelEventTicketsUseCase(repository);
        final var input = new CancelEventTicketsUseCase.Input(eventId.value());

        // when
        final var output = useCase.execute(input);
        final var replay = useCase.execute(input);

        // then
        Assertions.assertEquals(eventId.value(), output.eventId());
        Assertions.assertEquals(3, output.cancelledCount());
        Assertions.assertEquals(0, replay.cancelledCount());
        Assertions.assertEquals(4, repository.ticketsByEventId(eventId).size());
        for (final var ticket : new Ticket[]{paid, pending, processing, alreadyCancelled}) {
            Assertions.assertEquals(TicketStatus.CANCELLED, repository.ticketOfId(ticket.ticketId()).orElseThrow().status());
        }
        Assertions.assertEquals(TicketStatus.PENDING, repository.ticketOfId(other.ticketId()).orElseThrow().status());
    }

    @Test
    @DisplayName("Deve aceitar um evento sem ingressos")
    void testNoTickets() {
        // given
        final var useCase = new CancelEventTicketsUseCase(new InMemoryTicketRepository());

        // when
        final var output = useCase.execute(new CancelEventTicketsUseCase.Input(EventId.unique().value()));

        // then
        Assertions.assertEquals(0, output.cancelledCount());
    }
}
