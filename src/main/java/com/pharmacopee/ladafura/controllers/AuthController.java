package com.pharmacopee.ladafura.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.pharmacopee.ladafura.dto.auth.AuthMeResponse;
import com.pharmacopee.ladafura.dto.auth.ChangerCodeRequest;
import com.pharmacopee.ladafura.dto.auth.ConnexionRequest;
import com.pharmacopee.ladafura.dto.auth.ConnexionResponse;
import com.pharmacopee.ladafura.services.interfaces.IAuthService;
import com.pharmacopee.ladafura.services.interfaces.IConnexionTelephoneService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Authentification Générale", description = "Connexion par téléphone et code secret, résolution neutre de la session")
public class AuthController {

    private final IAuthService authService;
    private final IConnexionTelephoneService connexionService;

    @PostMapping("/connexion")
    @Operation(summary = "Se connecter avec son numéro de téléphone et son code secret",
               description = "Ouvre une session et renvoie son jeton, à envoyer ensuite dans l'en-tête Authorization (Bearer). "
                       + "Le compte est bloqué 15 minutes après 5 codes erronés. Si le code est provisoire, "
                       + "seul l'espace /api/v1/auth reste accessible jusqu'à son remplacement.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Session ouverte"),
        @ApiResponse(responseCode = "401", description = "Numéro de téléphone ou code secret incorrect"),
        @ApiResponse(responseCode = "403", description = "Compte désactivé"),
        @ApiResponse(responseCode = "429", description = "Compte temporairement bloqué après trop de codes erronés")
    })
    public ResponseEntity<ConnexionResponse> connecter(@Valid @RequestBody ConnexionRequest request) {
        return ResponseEntity.ok(connexionService.connecter(request));
    }

    @PostMapping("/deconnexion")
    @Operation(summary = "Fermer la session courante",
               description = "Invalide le jeton de session de la requête. Sans effet si aucune session n'est ouverte.",
               security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "204", description = "Session fermée")
    public ResponseEntity<Void> deconnecter() {
        connexionService.deconnecter();
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/code")
    @Operation(summary = "Changer son code secret",
               description = "Remplace le code du compte connecté (obligatoire après un code provisoire) et ferme ses autres sessions.",
               security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Code changé"),
        @ApiResponse(responseCode = "400", description = "Code actuel erroné ou nouveau code trop facile à deviner"),
        @ApiResponse(responseCode = "401", description = "Aucune session par téléphone ouverte")
    })
    public ResponseEntity<Void> changerCode(@Valid @RequestBody ChangerCodeRequest request) {
        connexionService.changerCode(request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    @Operation(summary = "Résolution neutre du profil et rôle utilisateur connecté",
               description = "Renvoie les informations du compte authentifié (nom, prénom, rôle, code provisoire ou non), "
                       + "pour une session par téléphone comme pour un jeton Firebase, sans supposer le rôle à l'avance.",
               security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Profil et rôle récupérés avec succès"),
        @ApiResponse(responseCode = "401", description = "Jeton d'authentification absent, expiré ou invalide"),
        @ApiResponse(responseCode = "403", description = "Compte inactif ou suspendu"),
        @ApiResponse(responseCode = "404", description = "Utilisateur non trouvé en base de données")
    })
    public ResponseEntity<AuthMeResponse> getMe() {
        log.info("Requête GET /api/v1/auth/me reçue");
        AuthMeResponse response = authService.getCurrentUser();
        return ResponseEntity.ok(response);
    }
}
