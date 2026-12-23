package com.pharmacopee.ladafura.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.pharmacopee.ladafura.Models.Maladie;
import com.pharmacopee.ladafura.dto.admin.maladie.AdminMaladieRequest;
import com.pharmacopee.ladafura.dto.admin.maladie.AdminMaladieResponse;
import com.pharmacopee.ladafura.enums.CategorieMaladie;
import com.pharmacopee.ladafura.enums.GraviteMaladie;
import com.pharmacopee.ladafura.repository.MaladieRepository;
import com.pharmacopee.ladafura.repository.PlanteRepository;
import com.pharmacopee.ladafura.services.impl.AdminMaladieServiceImpl;

@ExtendWith(MockitoExtension.class)
class AdminMaladieServiceImplTest {

    @Mock private MaladieRepository maladieRepository;
    @Mock private PlanteRepository planteRepository;
    @InjectMocks private AdminMaladieServiceImpl service;

    @Test
    @DisplayName("Création : catégorie, gravité et signes sont enregistrés, sans doublon")
    void creationAvecClassement() {
        when(maladieRepository.save(any(Maladie.class))).thenAnswer(appel -> appel.getArgument(0));

        AdminMaladieResponse reponse = service.createMaladie(AdminMaladieRequest.builder()
                .nom("Paludisme").categorie(CategorieMaladie.INFECTIEUSE).gravite(GraviteMaladie.SEVERE)
                .symptomes(List.of(" Fièvre ", "Frissons", "Fièvre")).build());

        assertThat(reponse.getCategorie()).isEqualTo(CategorieMaladie.INFECTIEUSE);
        assertThat(reponse.getGravite()).isEqualTo(GraviteMaladie.SEVERE);
        assertThat(reponse.getSymptomes()).containsExactly("Fièvre", "Frissons");
    }

    @Test
    @DisplayName("Modification : les signes retirés disparaissent")
    void modificationDuClassement() {
        Maladie maladie = Maladie.builder().id(1L).nom("Toux").symptomes(List.of("Gorge irritée", "Fièvre")).build();
        when(maladieRepository.findById(1L)).thenReturn(Optional.of(maladie));
        when(maladieRepository.save(maladie)).thenReturn(maladie);

        AdminMaladieResponse reponse = service.updateMaladie(1L, AdminMaladieRequest.builder()
                .nom("Toux").planteIds(null).symptomes(List.of("Gorge irritée")).build());

        assertThat(reponse.getSymptomes()).containsExactly("Gorge irritée");
        assertThat(reponse.getCategorie()).isNull();
    }

    @Test
    @DisplayName("Liste : la catégorie et le texte sont transmis à la recherche")
    void listeFiltree() {
        Pageable page = PageRequest.of(0, 10);
        when(maladieRepository.rechercher(CategorieMaladie.DIGESTIVE, "%ventre%", page))
                .thenReturn(new PageImpl<>(List.of(Maladie.builder().id(2L).nom("Maux de ventre").build())));

        assertThat(service.getAllMaladies(CategorieMaladie.DIGESTIVE, "ventre", page).getContent())
                .extracting(AdminMaladieResponse::getNom).containsExactly("Maux de ventre");
    }
}
