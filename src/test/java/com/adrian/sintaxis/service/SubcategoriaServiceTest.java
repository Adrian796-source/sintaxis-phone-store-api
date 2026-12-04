package com.adrian.sintaxis.service;

import org.springframework.test.context.ActiveProfiles;

import com.adrian.sintaxis.dto.SubcategoriaDTO;
import com.adrian.sintaxis.exception.ResourceNotFoundException;
import com.adrian.sintaxis.exception.ValoresInvalidosException;
import com.adrian.sintaxis.model.Accesorio;
import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Subcategoria;
import com.adrian.sintaxis.repository.AccesorioRepository;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.SubcategoriaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ActiveProfiles("test")
class SubcategoriaServiceTest {

    @Mock
    private SubcategoriaRepository subcategoriaRepository;

    @Mock
    private AccesorioRepository accesorioRepository;

    @Mock
    private CelularRepository celularRepository;

    @InjectMocks
    private SubcategoriaService subcategoriaService;

    private Subcategoria fundas;

    @BeforeEach
    void setUp() {
        fundas = new Subcategoria();
        fundas.setIdSubcategoria(1L);
        fundas.setNombre("Fundas");
        fundas.setTipo(Subcategoria.TIPO_ACCESORIO);
    }

    @Test
    void listarTodas_devuelveTodasLasSubcategoriasMapeadas() {
        Subcategoria cargadores = new Subcategoria();
        cargadores.setIdSubcategoria(2L);
        cargadores.setNombre("Cargadores");

        when(subcategoriaRepository.findAll()).thenReturn(Arrays.asList(fundas, cargadores));

        List<SubcategoriaDTO> resultado = subcategoriaService.listarTodas();

        assertThat(resultado).hasSize(2);
        assertThat(resultado.get(0).getIdSubcategoria()).isEqualTo(1L);
        assertThat(resultado.get(0).getNombre()).isEqualTo("Fundas");
        assertThat(resultado.get(1).getNombre()).isEqualTo("Cargadores");
    }

    @Test
    void guardar_creaSubcategoriaCuandoElNombreNoExiste() {
        when(subcategoriaRepository.existsByNombreIgnoreCase("Templados")).thenReturn(false);
        when(subcategoriaRepository.save(any(Subcategoria.class))).thenAnswer(inv -> {
            Subcategoria s = inv.getArgument(0);
            s.setIdSubcategoria(10L);
            return s;
        });

        SubcategoriaDTO dto = new SubcategoriaDTO(null, "  Templados  ");
        SubcategoriaDTO resultado = subcategoriaService.guardar(dto);

        assertThat(resultado.getIdSubcategoria()).isEqualTo(10L);
        assertThat(resultado.getNombre()).isEqualTo("Templados");
        assertThat(resultado.getTipo()).isEqualTo(Subcategoria.TIPO_ACCESORIO);
    }

    @Test
    void guardar_creaSubcategoriaDeCelularConTipoCelular() {
        when(subcategoriaRepository.existsByNombreIgnoreCase("Samsung")).thenReturn(false);
        when(subcategoriaRepository.save(any(Subcategoria.class))).thenAnswer(inv -> {
            Subcategoria s = inv.getArgument(0);
            s.setIdSubcategoria(20L);
            return s;
        });

        SubcategoriaDTO dto = new SubcategoriaDTO();
        dto.setNombre("Samsung");
        dto.setTipo(Subcategoria.TIPO_CELULAR);

        SubcategoriaDTO resultado = subcategoriaService.guardar(dto);

        assertThat(resultado.getIdSubcategoria()).isEqualTo(20L);
        assertThat(resultado.getNombre()).isEqualTo("Samsung");
        assertThat(resultado.getTipo()).isEqualTo(Subcategoria.TIPO_CELULAR);
    }

    @Test
    void listarPorTipo_celular_devuelveSoloSubcategoriasDeCelulares() {
        Subcategoria samsung = new Subcategoria();
        samsung.setIdSubcategoria(20L);
        samsung.setNombre("Samsung");
        samsung.setTipo(Subcategoria.TIPO_CELULAR);

        when(subcategoriaRepository.findByTipoIgnoreCaseOrderByNombreAsc(Subcategoria.TIPO_CELULAR))
                .thenReturn(List.of(samsung));

        List<SubcategoriaDTO> resultado = subcategoriaService.listarPorTipo("celular");

        assertThat(resultado).hasSize(1);
        assertThat(resultado.get(0).getNombre()).isEqualTo("Samsung");
        assertThat(resultado.get(0).getTipo()).isEqualTo(Subcategoria.TIPO_CELULAR);
    }

    @Test
    void listarPorTipo_accesorio_incluyeSubcategoriasHistoricasSinTipo() {
        Subcategoria historica = new Subcategoria();
        historica.setIdSubcategoria(2L);
        historica.setNombre("Cargadores");

        when(subcategoriaRepository.findByTipoIgnoreCaseOrTipoIsNullOrderByNombreAsc(Subcategoria.TIPO_ACCESORIO))
                .thenReturn(List.of(fundas, historica));

        List<SubcategoriaDTO> resultado = subcategoriaService.listarPorTipo("ACCESORIO");

        assertThat(resultado).hasSize(2);
        assertThat(resultado).extracting(SubcategoriaDTO::getNombre)
                .containsExactly("Fundas", "Cargadores");
        assertThat(resultado.get(1).getTipo()).isEqualTo(Subcategoria.TIPO_ACCESORIO);
    }

    @Test
    void guardar_lanzaExcepcionSiElNombreYaExisteIgnorandoMayusculas() {
        when(subcategoriaRepository.existsByNombreIgnoreCase("fundas")).thenReturn(true);

        SubcategoriaDTO dto = new SubcategoriaDTO(null, "fundas");

        assertThatThrownBy(() -> subcategoriaService.guardar(dto))
                .isInstanceOf(ValoresInvalidosException.class)
                .hasMessageContaining("Ya existe una subcategoría");

        verify(subcategoriaRepository, never()).save(any());
    }

    @Test
    void guardar_lanzaExcepcionSiElNombreEstaVacio() {
        SubcategoriaDTO dto = new SubcategoriaDTO(null, "   ");

        assertThatThrownBy(() -> subcategoriaService.guardar(dto))
                .isInstanceOf(ValoresInvalidosException.class)
                .hasMessageContaining("obligatorio");
    }

    @Test
    void actualizar_modificaElNombreDeLaSubcategoria() {
        when(subcategoriaRepository.findById(1L)).thenReturn(Optional.of(fundas));
        when(subcategoriaRepository.existsByNombreIgnoreCaseAndIdSubcategoriaNot("Fundas Premium", 1L))
                .thenReturn(false);
        when(subcategoriaRepository.save(any(Subcategoria.class))).thenAnswer(inv -> inv.getArgument(0));

        SubcategoriaDTO resultado = subcategoriaService.actualizar(1L, new SubcategoriaDTO(1L, "Fundas Premium"));

        assertThat(resultado.getNombre()).isEqualTo("Fundas Premium");
        assertThat(fundas.getNombre()).isEqualTo("Fundas Premium");
        assertThat(resultado.getTipo()).isEqualTo(Subcategoria.TIPO_ACCESORIO);
    }

    @Test
    void actualizar_permiteConvertirSubcategoriaEnCelular() {
        when(subcategoriaRepository.findById(1L)).thenReturn(Optional.of(fundas));
        when(subcategoriaRepository.existsByNombreIgnoreCaseAndIdSubcategoriaNot("Samsung", 1L))
                .thenReturn(false);
        when(subcategoriaRepository.save(any(Subcategoria.class))).thenAnswer(inv -> inv.getArgument(0));

        SubcategoriaDTO dto = new SubcategoriaDTO();
        dto.setNombre("Samsung");
        dto.setTipo(Subcategoria.TIPO_CELULAR);

        SubcategoriaDTO resultado = subcategoriaService.actualizar(1L, dto);

        assertThat(resultado.getNombre()).isEqualTo("Samsung");
        assertThat(resultado.getTipo()).isEqualTo(Subcategoria.TIPO_CELULAR);
        assertThat(fundas.getTipo()).isEqualTo(Subcategoria.TIPO_CELULAR);
    }

    @Test
    void actualizar_rechazaCambioATipoCelularSiTieneAccesoriosAsociados() {
        when(subcategoriaRepository.findById(1L)).thenReturn(Optional.of(fundas));
        when(subcategoriaRepository.existsByNombreIgnoreCaseAndIdSubcategoriaNot("Samsung", 1L))
                .thenReturn(false);
        when(accesorioRepository.countBySubcategoriaIdSubcategoria(1L)).thenReturn(2L);

        SubcategoriaDTO dto = new SubcategoriaDTO();
        dto.setNombre("Samsung");
        dto.setTipo(Subcategoria.TIPO_CELULAR);

        assertThatThrownBy(() -> subcategoriaService.actualizar(1L, dto))
                .isInstanceOf(ValoresInvalidosException.class)
                .hasMessageContaining("tiene accesorios asociados");

        verify(subcategoriaRepository, never()).save(any());
    }

    @Test
    void actualizar_lanzaExcepcionSiNoExisteLaSubcategoria() {
        when(subcategoriaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> subcategoriaService.actualizar(99L, new SubcategoriaDTO(99L, "Otra")))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("no encontrada");
    }

    @Test
    void actualizar_lanzaExcepcionSiElNuevoNombreYaPerteneceAOtraSubcategoria() {
        when(subcategoriaRepository.findById(1L)).thenReturn(Optional.of(fundas));
        when(subcategoriaRepository.existsByNombreIgnoreCaseAndIdSubcategoriaNot("Cargadores", 1L))
                .thenReturn(true);

        assertThatThrownBy(() -> subcategoriaService.actualizar(1L, new SubcategoriaDTO(1L, "Cargadores")))
                .isInstanceOf(ValoresInvalidosException.class)
                .hasMessageContaining("Ya existe otra subcategoría");
    }

    @Test
    void eliminar_desvinculaAccesoriosYEliminaLaSubcategoria() {
        Accesorio fundaIphone = new Accesorio();
        fundaIphone.setSubcategoria(fundas);
        Accesorio fundaSamsung = new Accesorio();
        fundaSamsung.setSubcategoria(fundas);

        when(subcategoriaRepository.findById(1L)).thenReturn(Optional.of(fundas));
        when(accesorioRepository.findBySubcategoriaIdSubcategoria(1L))
                .thenReturn(Arrays.asList(fundaIphone, fundaSamsung));

        subcategoriaService.eliminar(1L);

        assertThat(fundaIphone.getSubcategoria()).isNull();
        assertThat(fundaSamsung.getSubcategoria()).isNull();
        verify(accesorioRepository).saveAll(Arrays.asList(fundaIphone, fundaSamsung));
        verify(subcategoriaRepository).delete(fundas);
    }

    @Test
    void eliminar_desvinculaCelularesYEliminaLaSubcategoria() {
        Celular samsung = new Celular();
        samsung.setSubcategoria(fundas);

        when(subcategoriaRepository.findById(1L)).thenReturn(Optional.of(fundas));
        when(accesorioRepository.findBySubcategoriaIdSubcategoria(1L)).thenReturn(List.of());
        when(celularRepository.findBySubcategoriaIdSubcategoria(1L)).thenReturn(List.of(samsung));

        subcategoriaService.eliminar(1L);

        assertThat(samsung.getSubcategoria()).isNull();
        verify(celularRepository).saveAll(List.of(samsung));
        verify(subcategoriaRepository).delete(fundas);
    }

    @Test
    void eliminar_sinAccesoriosAsociados_eliminaLaSubcategoria() {
        when(subcategoriaRepository.findById(1L)).thenReturn(Optional.of(fundas));
        when(accesorioRepository.findBySubcategoriaIdSubcategoria(1L)).thenReturn(List.of());

        subcategoriaService.eliminar(1L);

        verify(accesorioRepository, never()).saveAll(any());
        verify(subcategoriaRepository).delete(fundas);
    }

    @Test
    void eliminar_lanzaExcepcionSiNoExisteLaSubcategoria() {
        when(subcategoriaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> subcategoriaService.eliminar(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("no encontrada");

        verify(subcategoriaRepository, never()).delete(any());
    }
}
