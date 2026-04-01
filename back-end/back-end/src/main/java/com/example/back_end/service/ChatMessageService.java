package com.example.back_end.service;

import com.example.back_end.model.Administrateur;
import com.example.back_end.model.Agence;
import com.example.back_end.model.ChatMessage;
import com.example.back_end.model.ContratReference;
import com.example.back_end.model.Utilisateur;
import com.example.back_end.repository.AdminRepository;
import com.example.back_end.repository.AgenceRepository;
import com.example.back_end.repository.ChatMessageRepository;
import com.example.back_end.repository.ContratReferenceRepository;
import com.example.back_end.repository.UtilisateurRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Collections;
import java.util.stream.Collectors;

@Service
public class ChatMessageService {

    private final ChatMessageRepository chatMessageRepository;
    private final AgenceRepository agenceRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final ContratReferenceRepository contratReferenceRepository;
    private final AdminRepository adminRepository;

    public ChatMessageService(ChatMessageRepository chatMessageRepository,
                              AgenceRepository agenceRepository,
                              UtilisateurRepository utilisateurRepository,
                              ContratReferenceRepository contratReferenceRepository,
                              AdminRepository adminRepository) {
        this.chatMessageRepository = chatMessageRepository;
        this.agenceRepository = agenceRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.contratReferenceRepository = contratReferenceRepository;
        this.adminRepository = adminRepository;
    }

    public ChatMessage sendMessage(ChatMessage message) {
        validateAccess(message);
        return chatMessageRepository.save(message);
    }

    public List<ChatMessage> getMessages(String userId, String partnerId) {
        return chatMessageRepository.findBySenderIdAndReceiverIdOrSenderIdAndReceiverIdOrderByCreatedAt(
                userId, partnerId, partnerId, userId);
    }

    public List<ChatMessage> getAllMyMessages(String userId) {
        return chatMessageRepository.findBySenderIdOrReceiverIdOrderByCreatedAt(userId, userId);
    }

    public List<Interlocutor> getInterlocutors(String userId, String role) {
        if ("ADMIN".equalsIgnoreCase(role)) {
            // Admin sees all agents
            return agenceRepository.findAll().stream()
                    .map(a -> new Interlocutor(a.getId(), a.getNomAgence(), "AGENT"))
                    .collect(Collectors.toList());
        } else if ("AGENT".equalsIgnoreCase(role)) {
            // Agent sees all their clients + Admin
            Agence agence = agenceRepository.findById(userId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Agence not found"));
            
            List<Interlocutor> result = new ArrayList<>();
            // Adding Admin
            adminRepository.findAll().stream().findFirst().ifPresent(admin -> {
                result.add(new Interlocutor(admin.getId(), "Administrateur Principal", "ADMIN"));
            });
            
            // Adding Clients that have a contract with this agency
            String nomAgence = agence.getNomAgence();
            List<String> userCins = contratReferenceRepository.findAll().stream()
                    .filter(c -> nomAgence != null && nomAgence.equals(c.getNomAgence()))
                    .map(ContratReference::getCin)
                    .distinct()
                    .collect(Collectors.toList());
            
            if (!userCins.isEmpty()) {
                utilisateurRepository.findByCinIn(userCins).stream()
                        .map(u -> new Interlocutor(u.getId(), u.getNom(), "UTILISATEUR"))
                        .forEach(result::add);
            }
            return result;
        } else if ("UTILISATEUR".equalsIgnoreCase(role)) {
            // Client sees their agency's agent
            Utilisateur user = utilisateurRepository.findById(userId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur not found"));
            
            List<ContratReference> contrats = contratReferenceRepository.findByCinOrderByDateFinContratDesc(user.getCin());
            List<String> agenceNames = contrats.stream()
                    .map(ContratReference::getNomAgence)
                    .distinct()
                    .collect(Collectors.toList());
                    
            return agenceRepository.findAll().stream()
                    .filter(a -> agenceNames.contains(a.getNomAgence()))
                    .map(a -> new Interlocutor(a.getId(), a.getNomAgence(), "AGENT"))
                    .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    public static class Interlocutor {
        public String id;
        public String name;
        public String role;

        public Interlocutor(String id, String name, String role) {
            this.id = id;
            this.name = name;
            this.role = role;
        }
    }

    private void validateAccess(ChatMessage message) {
        String sRole = message.getSenderRole();
        String rRole = message.getReceiverRole();

        if ("ADMIN".equalsIgnoreCase(sRole) && "AGENT".equalsIgnoreCase(rRole)) return;
        if ("AGENT".equalsIgnoreCase(sRole) && "ADMIN".equalsIgnoreCase(rRole)) return;

        if ("AGENT".equalsIgnoreCase(sRole) && "UTILISATEUR".equalsIgnoreCase(rRole)) {
            if (isClientOfAgency(message.getReceiverId(), message.getSenderId())) return;
        }
        if ("UTILISATEUR".equalsIgnoreCase(sRole) && "AGENT".equalsIgnoreCase(rRole)) {
            if (isClientOfAgency(message.getSenderId(), message.getReceiverId())) return;
        }

        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Communication non autorisée.");
    }

    private boolean isClientOfAgency(String utilisateurId, String agenceId) {
        Optional<Utilisateur> userOpt = utilisateurRepository.findById(utilisateurId);
        Optional<Agence> agenceOpt = agenceRepository.findById(agenceId);
        if (userOpt.isEmpty() || agenceOpt.isEmpty()) return false;
        String nomA = agenceOpt.get().getNomAgence();
        return contratReferenceRepository.findByCinOrderByDateFinContratDesc(userOpt.get().getCin()).stream()
                .anyMatch(c -> nomA != null && nomA.equals(c.getNomAgence()));
    }
}
