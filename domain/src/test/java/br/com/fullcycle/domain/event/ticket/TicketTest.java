package br.com.fullcycle.domain.event.ticket;

import br.com.fullcycle.domain.customer.Customer;
import br.com.fullcycle.domain.customer.CustomerId;
import br.com.fullcycle.domain.event.Event;
import br.com.fullcycle.domain.event.EventId;
import br.com.fullcycle.domain.partner.Partner;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

public class TicketTest {

    @Test
    @DisplayName("Deve criar um ticket")
    public void testReserveTicket() throws Exception {
        // given
        final var aPartner =
                Partner.newPartner("John Doe", "41.536.538/0001-00", "john.doe@gmail.com");

        final var aCustomer =
                Customer.newCustomer("John Doe", "123.456.789-01", "john.doe@gmail.com");

        final var anEvent =
                Event.newEvent("Disney on Ice", "2021-01-01", 10, aPartner);

        final var expectedTickets = 1;
        final var expectedTicketOrder = 1;
        final var expectedTicketStatus = TicketStatus.PENDING;
        final var expectedEventId = anEvent.eventId();
        final var expectedCustomerId = aCustomer.customerId();

        // when
        final var actualTicket = Ticket.newTicket(aCustomer.customerId(), anEvent.eventId());

        // then
        Assertions.assertNotNull(actualTicket.ticketId());
        Assertions.assertNotNull(actualTicket.reservedAt());
        Assertions.assertNull(actualTicket.paidAt());
        Assertions.assertEquals(expectedEventId, actualTicket.eventId());
        Assertions.assertEquals(expectedCustomerId, actualTicket.customerId());
        Assertions.assertEquals(expectedTicketStatus, actualTicket.status());
    }

    @Test
    @DisplayName("Deve cancelar um ingresso em qualquer status de forma idempotente")
    public void testCancelTicket() {
        // given
        final var customerId = CustomerId.unique();
        final var eventId = EventId.unique();
        final var reservedAt = Instant.now();

        for (final var status : TicketStatus.values()) {
            final var paidAt = status == TicketStatus.PAID ? Instant.now() : null;
            final var ticket = new Ticket(TicketId.unique(), customerId, eventId, status, paidAt, reservedAt);

            // when
            ticket.cancel();
            ticket.cancel();

            // then
            Assertions.assertEquals(TicketStatus.CANCELLED, ticket.status());
            Assertions.assertEquals(customerId, ticket.customerId());
            Assertions.assertEquals(eventId, ticket.eventId());
            Assertions.assertEquals(reservedAt, ticket.reservedAt());
            Assertions.assertEquals(paidAt, ticket.paidAt());
            Assertions.assertTrue(ticket.allDomainEvents().isEmpty());
        }
    }

}
