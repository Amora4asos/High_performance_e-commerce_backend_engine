package com.ecommerceengine.ecommerce_engine.repository;

import com.ecommerceengine.ecommerce_engine.model.BatchJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BatchJobRepository extends JpaRepository<BatchJob, Long> {

    Optional<BatchJob> findByJobNameAndStatus(String jobName, BatchJob.JobStatus status);

    List<BatchJob> findTop20ByOrderByCreatedAtDesc();

    List<BatchJob> findByStatusOrderByCreatedAtDesc(BatchJob.JobStatus status);
}
