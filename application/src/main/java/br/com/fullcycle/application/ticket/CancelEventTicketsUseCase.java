package br.com.fullcycle.application.ticket;

import br.com.fullcycle.application.UseCase;
import br.com.fullcycle.domain.event.EventId;
import br.com.fullcycle.domain.event.ticket.TicketRepository;
import br.com.fullcycle.domain.event.ticket.TicketStatus;

import java.util.Objects;

public class CancelEventTicketsUseCase
        extends UseCase<CancelEventTicketsUseCase.Input, CancelEventTicketsUseCase.Output> {

    private final TicketRepository ticketRepository;

    public CancelEventTicketsUseCase(final TicketRepository ticketRepository) {
        this.ticketRepository = Objects.requireNonNull(ticketRepository);
    }

    @Override
    public Output execute(final Input input) {
        final var eventId = EventId.with(input.eventId());
        final var tickets = ticketRepository.ticketsByEventId(eventId);

        int cancelledCount = 0;
        for (final var ticket : tickets) {
            if (ticket.status() != TicketStatus.CANCELLED) {
                ticket.cancel();
                ticketRepository.update(ticket);
                cancelledCount++;
            }
        }

        return new Output(eventId.value(), cancelledCount);
    }

    public record Input(String eventId) {
    }

    public record Output(String eventId, int cancelledCount) {
    }
}
