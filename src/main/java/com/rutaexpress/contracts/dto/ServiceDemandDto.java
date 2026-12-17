package com.rutaexpress.contracts.dto;

/** Servicio del catálogo y cantidad de envíos creados que lo solicitaron. */
public record ServiceDemandDto(String serviceType, long requestCount) {
}
