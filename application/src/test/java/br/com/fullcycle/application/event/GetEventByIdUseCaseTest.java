package br.com.fullcycle.application.event;

import br.com.fullcycle.application.repository.InMemoryEventRepository;
import br.com.fullcycle.domain.event.Event;
import br.com.fullcycle.domain.event.EventId;
import br.com.fullcycle.domain.partner.Partner;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GetEventByIdUseCaseTest {

    @Test
    @DisplayName("Deve consultar o estado atual e os dados do evento")
    void testGetEvent() {
        // given
        final var repository = new InMemoryEventRepository();
        final var partner = Partner.newPartner("Disney", "41.536.538/0001-00", "disney@gmail.com");
        final var event = repository.create(Event.newEvent("Disney on Ice", "2021-01-01", 10, partner));
        final var useCase = new GetEventByIdUseCase(repository);
        final var input = new GetEventByIdUseCase.Input(event.eventId().value());

        // when
        final var active = useCase.execute(input).orElseThrow();
        new CancelEventUseCase(repository).execute(new CancelEventUseCase.Input(input.id()));
        final var cancelled = useCase.execute(input).orElseThrow();

        // then
        Assertions.assertEquals(new GetEventByIdUseCase.Output(input.id(), "Disney on Ice", "2021-01-01", 10, "ACTIVE"), active);
        Assertions.assertEquals(new GetEventByIdUseCase.Output(input.id(), "Disney on Ice", "2021-01-01", 10, "CANCELLED"), cancelled);
    }

    @Test
    @DisplayName("Deve retornar Optional vazio quando o evento não existe")
    void testNotFound() {
        // given
        final var useCase = new GetEventByIdUseCase(new InMemoryEventRepository());

        // when
        final var output = useCase.execute(new GetEventByIdUseCase.Input(EventId.unique().value()));

        // then
        Assertions.assertTrue(output.isEmpty());
    }
}
