package br.com.fullcycle.application.event;

import br.com.fullcycle.application.repository.InMemoryEventRepository;
import br.com.fullcycle.domain.event.Event;
import br.com.fullcycle.domain.event.EventCancelled;
import br.com.fullcycle.domain.event.EventId;
import br.com.fullcycle.domain.event.EventStatus;
import br.com.fullcycle.domain.exceptions.ValidationException;
import br.com.fullcycle.domain.partner.Partner;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CancelEventUseCaseTest {

    private InMemoryEventRepository repository;
    private CancelEventUseCase useCase;
    private Event event;

    @BeforeEach
    void setUp() {
        repository = new InMemoryEventRepository();
        useCase = new CancelEventUseCase(repository);
        final var partner = Partner.newPartner("Disney", "41.536.538/0001-00", "disney@gmail.com");
        event = repository.create(Event.newEvent("Disney on Ice", "2021-01-01", 10, partner));
    }

    @Test
    @DisplayName("Deve cancelar e persistir um evento ativo")
    void testCancel() {
        // given
        final var input = new CancelEventUseCase.Input(event.eventId().value());

        // when
        final var output = useCase.execute(input);

        // then
        Assertions.assertEquals(input.id(), output.id());
        Assertions.assertEquals("CANCELLED", output.status());
        final var saved = repository.eventOfId(event.eventId()).orElseThrow();
        Assertions.assertEquals(EventStatus.CANCELLED, saved.status());
        Assertions.assertInstanceOf(EventCancelled.class, saved.allDomainEvents().iterator().next());
    }

    @Test
    @DisplayName("Não deve cancelar um evento inexistente")
    void testNotFound() {
        // given
        final var input = new CancelEventUseCase.Input(EventId.unique().value());

        // when
        final var error = Assertions.assertThrows(ValidationException.class, () -> useCase.execute(input));

        // then
        Assertions.assertEquals("Event not found", error.getMessage());
    }

    @Test
    @DisplayName("Não deve cancelar um evento já cancelado")
    void testAlreadyCancelled() {
        // given
        final var input = new CancelEventUseCase.Input(event.eventId().value());
        useCase.execute(input);

        // when
        final var error = Assertions.assertThrows(ValidationException.class, () -> useCase.execute(input));

        // then
        Assertions.assertEquals("Event already cancelled", error.getMessage());
        Assertions.assertEquals(1, event.allDomainEvents().size());
    }
}
