package com.example.presencencl_backend.dto.rapport;
/**
 * Composant du backend PresenceNCL chargé de RapportFichier.
 */
public record RapportFichier(byte[] contenu, String nomFichier, String typeContenu) {}
