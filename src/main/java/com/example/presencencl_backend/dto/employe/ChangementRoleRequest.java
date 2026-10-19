package com.example.presencencl_backend.dto.employe;

import com.example.presencencl_backend.enumerate.Role;
import jakarta.validation.constraints.NotNull;

/**
 * Composant du backend PresenceNCL chargé de ChangementRoleRequest.
 */

public record ChangementRoleRequest(
        @NotNull(message = "Le rôle est obligatoire (EMPLOYE ou ADMIN)")
        Role role
) {
}
