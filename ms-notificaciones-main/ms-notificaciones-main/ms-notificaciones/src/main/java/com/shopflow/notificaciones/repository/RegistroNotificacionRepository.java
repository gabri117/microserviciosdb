package com.shopflow.notificaciones.repository;

import com.shopflow.notificaciones.entity.RegistroNotificacion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistroNotificacionRepository extends JpaRepository<RegistroNotificacion, Long> {
}