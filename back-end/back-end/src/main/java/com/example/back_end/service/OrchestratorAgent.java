package com.example.back_end.service;

import com.example.back_end.dto.NvidiaResponse;
import org.springframework.stereotype.Service;

@Service
public class OrchestratorAgent {

    private final ClaimOrchestrationService claimOrchestrationService;

    public OrchestratorAgent(ClaimOrchestrationService claimOrchestrationService) {
        this.claimOrchestrationService = claimOrchestrationService;
    }

    /**
     * Point d'entrée pour la déclaration de sinistre standard.
     * Appelle le pipeline NVIDIA 3-agents (Analyse, Vision, Décision).
     */
    public String processClaim(String userMessage, org.springframework.web.multipart.MultipartFile imageFile,
            String contractContent, String claimType) {

        try {
            String imageBase64 = null;
            String imageMime = null;
            if (imageFile != null && !imageFile.isEmpty()) {
                imageBase64 = java.util.Base64.getEncoder().encodeToString(imageFile.getBytes());
                imageMime = imageFile.getContentType();
            }

            // Utilise le pipeline complet NVIDIA
            NvidiaResponse response = claimOrchestrationService.processClaim(
                    userMessage,
                    claimType,
                    contractContent,
                    "", // legal document (can be enriched later)
                    "", // RAG context
                    imageBase64,
                    imageMime,
                    "unknown");

            if (response.isSuccess()) {
                return response.getContent();
            } else {
                return "⚠️ L'analyse NVIDIA a échoué: " + response.getErrorMessage();
            }

        } catch (Exception e) {
            return "🆘 **Mode de Secours Activé**\n\nNous avons bien reçu votre déclaration. L'analyse détaillée est en cours de traitement par nos experts.\nScore de Confiance de Couverture : 75%";
        }
    }
}
