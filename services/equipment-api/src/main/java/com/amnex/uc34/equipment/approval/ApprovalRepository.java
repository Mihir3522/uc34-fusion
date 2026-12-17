package com.amnex.uc34.equipment.approval;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApprovalRepository extends JpaRepository<ApprovalRequest, Long> {
    List<ApprovalRequest> findAllByOrderByRequestedAtDesc(Pageable page);

    boolean existsByRequestTypeAndSubjectAndStatus(String requestType, String subject, ApprovalRules.Status status);
}
