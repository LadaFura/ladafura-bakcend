package com.pharmacopee.ladafura.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.pharmacopee.ladafura.Models.FichierMediaStocke;
import com.pharmacopee.ladafura.repository.FichierMediaStockeRepository;
import com.pharmacopee.ladafura.services.storage.LocalFileStorageServiceImpl;

/**
 * Synchronisation des médias au démarrage : elle ne doit charger le contenu binaire que des
 * fichiers manquants, pour tenir dans les 512 Mo de l'instance gratuite de Render.
 */
@ExtendWith(MockitoExtension.class)
class LocalFileStorageSyncTest {

    @Mock
    private FichierMediaStockeRepository fichierMediaStockeRepository;

    @InjectMocks
    private LocalFileStorageServiceImpl storageService;

    @TempDir
    Path dossierUploads;

    private String prefixe;

    @BeforeEach
    void configurerDossier() {
        String base = dossierUploads.toAbsolutePath().normalize().toString();
        ReflectionTestUtils.setField(storageService, "baseUploadDir", base);
        prefixe = "/" + base + "/";
    }

    @Test
    @DisplayName("Synchronisation - envoie en base un fichier présent seulement sur le disque")
    void envoieFichierLocalAbsentDeLaBase() throws Exception {
        Files.createDirectories(dossierUploads.resolve("plantes"));
        Files.write(dossierUploads.resolve("plantes/baobab.jpg"), new byte[] {1, 2, 3});
        when(fichierMediaStockeRepository.findAllChemins()).thenReturn(List.of());

        storageService.syncMediaFilesOnStartup();

        ArgumentCaptor<FichierMediaStocke> captor = ArgumentCaptor.forClass(FichierMediaStocke.class);
        verify(fichierMediaStockeRepository).save(captor.capture());
        assertThat(captor.getValue().getChemin()).isEqualTo(prefixe + "plantes/baobab.jpg");
        assertThat(captor.getValue().getTaille()).isEqualTo(3L);
        verify(fichierMediaStockeRepository, never()).findByChemin(anyString());
    }

    @Test
    @DisplayName("Synchronisation - restaure sur le disque un média présent seulement en base")
    void restaureMediaAbsentDuDisque() throws Exception {
        String chemin = prefixe + "produits/karite.png";
        when(fichierMediaStockeRepository.findAllChemins()).thenReturn(List.of(chemin));
        when(fichierMediaStockeRepository.findByChemin(chemin)).thenReturn(Optional.of(
                FichierMediaStocke.builder().chemin(chemin).donnees(new byte[] {9, 8}).build()));

        storageService.syncMediaFilesOnStartup();

        assertThat(Files.readAllBytes(dossierUploads.resolve("produits/karite.png"))).containsExactly(9, 8);
        verify(fichierMediaStockeRepository, never()).save(any());
    }

    @Test
    @DisplayName("Synchronisation - ne charge aucun contenu quand disque et base sont alignés")
    void neChargeRienQuandToutEstSynchronise() throws Exception {
        Files.write(dossierUploads.resolve("deja.jpg"), new byte[] {4});
        when(fichierMediaStockeRepository.findAllChemins()).thenReturn(List.of(prefixe + "deja.jpg"));

        storageService.syncMediaFilesOnStartup();

        verify(fichierMediaStockeRepository, times(1)).findAllChemins();
        verify(fichierMediaStockeRepository, never()).findByChemin(anyString());
        verify(fichierMediaStockeRepository, never()).save(any());
    }

    @Test
    @DisplayName("Synchronisation - ignore un chemin en base qui sortirait du dossier uploads")
    void ignoreCheminHorsDossier() throws Exception {
        when(fichierMediaStockeRepository.findAllChemins()).thenReturn(List.of(prefixe + "../evasion.txt"));

        storageService.syncMediaFilesOnStartup();

        verify(fichierMediaStockeRepository, never()).findByChemin(anyString());
        assertThat(Files.exists(dossierUploads.getParent().resolve("evasion.txt"))).isFalse();
    }
}
