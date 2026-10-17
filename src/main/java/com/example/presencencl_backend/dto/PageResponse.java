package com.example.presencencl_backend.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Page de resultats (format stable, independant de Spring Data).
 *
 * @param contenu       elements de la page
 * @param page          numero de la page (commence a 0)
 * @param taille        nombre d'elements demandes par page
 * @param totalElements nombre total d'elements correspondant a la recherche
 * @param totalPages    nombre total de pages
 */
public record PageResponse<T>(
        List<T> contenu,
        int page,
        int taille,
        long totalElements,
        int totalPages,
        boolean premiere,
        boolean derniere
) {

    public static <E, T> PageResponse<T> depuis(Page<E> page, Function<E, T> conversion) {
        return new PageResponse<>(
                page.getContent().stream().map(conversion).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast()
        );
    }
}
