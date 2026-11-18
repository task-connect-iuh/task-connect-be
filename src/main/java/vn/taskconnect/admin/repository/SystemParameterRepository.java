package vn.taskconnect.admin.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.admin.entity.SystemParameter;

/** Truy xuat du lieu bang system_parameters. Chi module Admin duoc inject truc tiep - module khac goi qua AdminFacade. */
public interface SystemParameterRepository extends JpaRepository<SystemParameter, String> {

    List<SystemParameter> findAllByOrderByParamKeyAsc();

    Optional<SystemParameter> findByParamKey(String paramKey);
}
