package com.jobify.repository;

import com.jobify.entities.HrMailSentHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface HrMailSentHistoryRepository extends JpaRepository<HrMailSentHistory, Long> {

    @Query("""
            SELECT h FROM HrMailSentHistory h
            JOIN FETCH h.hrUserMapping m
            JOIN FETCH m.hr
            JOIN FETCH m.user
            ORDER BY h.createdTime DESC
            """)
    List<HrMailSentHistory> findAllOrderByCreatedTimeDesc();

    @Query("""
            SELECT h FROM HrMailSentHistory h
            JOIN FETCH h.hrUserMapping m
            JOIN FETCH m.hr
            JOIN FETCH m.user
            WHERE h.id = :id
            """)
    Optional<HrMailSentHistory> findWithContactById(Long id);

    boolean existsByFollowUpOf_IdAndStatus(Long followUpOfId, String status);
}
