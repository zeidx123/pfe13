package com.example.back_end.service;

import com.example.back_end.dto.NvidiaResponse;
import org.springframework.stereotype.Service;

@Service
public class OrchestratorAgent {

    private final ClaimOrchestrationService claimOrchestrationService;
    private final ClaimAnalysisFallbackService claimAnalysisFallbackService;

    public OrchestratorAgent(ClaimOrchestrationService claimOrchestrationService,
            ClaimAnalysisFallbackService claimAnalysisFallbackService) {
        this.claimOrchestrationService = claimOrchestrationService;
        this.claimAnalysisFallbackService = claimAnalysisFallbackService;
    }

    /**
     * Point d'entrée pour la déclaration de sinistre standard.
     * Appelle le pipeline NVIDIA 3-agents (Analyse, Vision, Décision).
     */
    /**
     * @param insuredId CIN ou identifiant assuré (contexte dossier AssurGo)
     */
    public String processClaim(String userMessage, org.springframework.web.multipart.MultipartFile imageFile,
            String contractContent, String claimType, String supportingDocumentsText, String insuredId) {

        try {
            String imageBase64 = null;
            String imageMime = null;
            if (imageFile != null && !imageFile.isEmpty()) {
                imageBase64 = java.util.Base64.getEncoder().encodeToString(imageFile.getBytes());
                imageMime = imageFile.getContentType();
            }

            String id = (insuredId != null && !insuredId.isBlank()) ? insuredId : "unknown";

            // Utilise le pipeline complet NVIDIA
            NvidiaResponse response = claimOrchestrationService.processClaim(
                    userMessage,
                    claimType,
                    contractContent,
                    "", // legal document (can be enriched later)
                    "", // RAG context
                    imageBase64,
                    imageMime,
                    id,
                    supportingDocumentsText != null ? supportingDocumentsText : "");

            if (response.isSuccess()) {
                return response.getContent();
            }

            return claimAnalysisFallbackService.buildFallbackOrchestratorJson(userMessage, claimType, null, null,
                    response.getErrorMessage());

        } catch (Exception e) {
            return claimAnalysisFallbackService.buildFallbackOrchestratorJson(userMessage, claimType, null, null,
                    e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }
}
