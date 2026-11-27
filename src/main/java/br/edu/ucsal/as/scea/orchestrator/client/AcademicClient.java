package br.edu.ucsal.as.scea.orchestrator.client;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.DeleteExchange;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PatchExchange;
import org.springframework.web.service.annotation.PostExchange;
import org.springframework.web.service.annotation.PutExchange;

/**
 * The steps of the professor in the academic-service and their compensations (EST-05), for the sagas
 * ORQ-02 to ORQ-04. Mirrors {@code InternalProfessorController} of TEDUND2BESMATT1GR2_ACADEMIC, plus the
 * public read of a professor, which the saga of the edition uses to undo it whole (ORQ-03).
 */
@HttpExchange
public interface AcademicClient {

    /** The professor as it is, before an edition (ORQ-03); the public route, with the token of the administrator. */
    @GetExchange("/professors/{id}")
    Professor get(@PathVariable UUID id);

    /** ORQ-02, step 1: the professor without account. */
    @PostExchange("/internal/professors")
    Professor register(@RequestBody NewProfessor professor);

    /** ORQ-02, compensation: removes the professor just registered. */
    @DeleteExchange("/internal/professors/{id}")
    void removeAfterFailedRegistration(@PathVariable UUID id);

    /** ORQ-03, step 1: the new data, answering the e-mail the professor had. */
    @PutExchange("/internal/professors/{id}")
    UpdatedProfessor update(@PathVariable UUID id, @RequestBody ProfessorChanges changes);

    /** ORQ-03, compensation: gives back the previous e-mail. */
    @PutExchange("/internal/professors/{id}/email")
    Professor restoreEmail(@PathVariable UUID id, @RequestBody Email email);

    /** ORQ-04, step 1: deactivates with the reason (RF017). */
    @PatchExchange("/internal/professors/{id}/deactivate")
    Professor deactivate(@PathVariable UUID id, @RequestBody Reason reason);

    /** ORQ-04, compensation: active again, with a new entry in the history. */
    @PatchExchange("/internal/professors/{id}/reactivate")
    Professor reactivate(@PathVariable UUID id);

    record NewProfessor(UUID centerId, String registrationNumber, String fullName, String email, String phone) {
    }

    record ProfessorChanges(String registrationNumber, String fullName, String email, String phone) {
    }

    record Email(String email) {
    }

    record Reason(String reason) {
    }

    record UpdatedProfessor(Professor professor, String previousEmail) {
    }

    /** The {@code ProfessorResponse} of the academic-service, which the sagas answer to the front-end. */
    record Professor(UUID id, UUID accountId, UUID centerId, String centerName, String registrationNumber,
                     String fullName, String email, String phone, LocalDate registeredAt, String status,
                     List<StatusEntry> statusHistory) {

        /** The data an edition changes, to write them back when the saga is undone (ORQ-03). */
        public ProfessorChanges changes() {
            return new ProfessorChanges(registrationNumber, fullName, email, phone);
        }

        /** The same professor with the account the saga just created (ORQ-02). */
        public Professor withAccount(UUID account) {
            return new Professor(id, account, centerId, centerName, registrationNumber, fullName, email, phone,
                    registeredAt, status, statusHistory);
        }
    }

    record StatusEntry(UUID id, String status, String reason, Instant changedAt, UUID changedByAccountId) {
    }
}
