package vn.taskconnect.admin.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.admin.entity.SystemParameterChange;

/** Truy xuat du lieu bang system_parameter_changes. Chi module Admin duoc inject truc tiep - module khac goi qua AdminFacade. */
public interface SystemParameterChangeRepository extends JpaRepository<SystemParameterChange, java.util.UUID> {

    Page<SystemParameterChange> findByParamKeyOrderByChangedAtDesc(String paramKey, Pageable pageable);
}
