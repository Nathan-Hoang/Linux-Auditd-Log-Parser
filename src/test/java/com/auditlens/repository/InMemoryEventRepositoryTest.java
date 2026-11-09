package com.auditlens.repository;

import com.auditlens.model.AuditEvent;
import com.auditlens.service.EventClassifier;
import org.junit.jupiter.api.Test;
import java.util.*;
import static com.auditlens.support.EventFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class InMemoryEventRepositoryTest {
    private final EventRepository repository = new InMemoryEventRepository();
    private AuditEvent event(String type) { return new EventClassifier().classify(List.of(record(type, 1, Map.of()))); }

    @Test void operationsKeepOrderDuplicatesAndAccurateSize() {
        assertEquals(0, repository.size()); assertTrue(repository.findAll().isEmpty());
        var a = event("EXECVE"); var b = event("USER_AUTH");
        repository.add(a); repository.addAll(List.of(b, a)); repository.addAll(List.of());
        assertEquals(3, repository.size()); assertEquals(List.of(a, b, a), repository.findAll());
        repository.clear(); repository.clear(); assertEquals(0, repository.size());
        repository.add(b); assertEquals(List.of(b), repository.findAll());
    }

    @Test void snapshotsAndInputCollectionsCannotMutateStorage() {
        var a = event("PATH"); var input = new ArrayList<>(List.of(a));
        repository.addAll(input); input.clear();
        var snapshot = repository.findAll();
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
        repository.clear(); repository.add(event("EXECVE"));
        assertEquals(List.of(a), snapshot);
        assertNotEquals(snapshot, repository.findAll());
    }

    @Test void invalidBatchIsRejectedBeforeAnyPartialAppend() {
        var old = event("PATH"); repository.add(old);
        assertThrows(NullPointerException.class, () -> repository.add(null));
        assertThrows(NullPointerException.class, () -> repository.addAll(null));
        assertThrows(NullPointerException.class, () -> repository.addAll(Arrays.asList(event("EXECVE"), null)));
        assertEquals(List.of(old), repository.findAll()); assertEquals(1, repository.size());
    }
}
