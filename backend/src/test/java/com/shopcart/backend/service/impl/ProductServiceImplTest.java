package com.shopcart.backend.service.impl;

import com.shopcart.backend.dto.ProductFilterCriteriaDto;
import com.shopcart.backend.dto.ProductRequestDto;
import com.shopcart.backend.dto.ProductResponseDto;
import com.shopcart.backend.entity.Category;
import com.shopcart.backend.entity.Product;
import com.shopcart.backend.exception.ErrorCode;
import com.shopcart.backend.exception.ResourceNotFoundException;
import com.shopcart.backend.repository.CategoryRepository;
import com.shopcart.backend.repository.ProductRepository;
import com.shopcart.backend.response.PageResponse;
import com.shopcart.backend.service.FileStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ProductServiceImplTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private FileStorageService fileStorageService;

    @InjectMocks
    private ProductServiceImpl productService;

    @Test
    void createProduct_whenCategoryExists_shouldSaveAndReturnProductResponseDto() {

        // 1. ARRANGE
        Category category = Category.builder()
                .id(5L)
                .name("Electronics")
                .slug("electronics")
                .build();

        ProductRequestDto request = new ProductRequestDto();
        request.setName("Wireless Mouse");
        request.setDescription("Ergonomic 2.4GHz wireless mouse");
        request.setPrice(new BigDecimal("1499.00"));
        request.setStockQuantity(25);
        request.setCategoryId(5L);

        when(categoryRepository.findById(5L))
                .thenReturn(Optional.of(category));

        when(productRepository.save(any(Product.class)))
                .thenAnswer(invocationOnMock -> {
                    Product toSave = invocationOnMock.getArgument(0);
                    toSave.setId(101L);
                    return toSave;
                });

        // 2. ACT
        ProductResponseDto response = productService.createProduct(request);

        // 3. ASSERT
        ArgumentCaptor<Product>  productCaptor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(productCaptor.capture());

        Product capturedProduct = productCaptor.getValue();
        assertEquals("Wireless Mouse", capturedProduct.getName());
        assertEquals("Ergonomic 2.4GHz wireless mouse", capturedProduct.getDescription());
        assertEquals(0, new BigDecimal("1499.00").compareTo(capturedProduct.getPrice()));
        assertEquals(25, capturedProduct.getStockQuantity());
        assertSame(category, capturedProduct.getCategory());

        assertNotNull(response);
        assertEquals(101L, response.getId());
        assertEquals("Wireless Mouse", response.getName());
        assertEquals("Ergonomic 2.4GHz wireless mouse", response.getDescription());
        assertEquals(0, new BigDecimal("1499.00").compareTo(response.getPrice()));
        assertEquals(25, response.getStockQuantity());
        assertNull(response.getImageUrl());

        assertNotNull(response.getCategory());
        assertEquals(5L, response.getCategory().getId());
        assertEquals("Electronics", response.getCategory().getName());
        assertEquals("electronics", response.getCategory().getSlug());

        verify(categoryRepository).findById(5L);
    }

    @Test
    void createProduct_whenCategoryDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE
        ProductRequestDto request = new ProductRequestDto();
        request.setName("Wireless Mouse");
        request.setDescription("Ergonomic 2.4GHz wireless mouse");
        request.setPrice(new BigDecimal("1499.00"));
        request.setStockQuantity(25);
        request.setCategoryId(99L);

        when(categoryRepository.findById(99L))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> productService.createProduct(request)
        );

        assertEquals(ErrorCode.CATEGORY_NOT_FOUND, exception.getErrorCode());
        assertEquals("Category not found with ID: 99", exception.getMessage());

        verify(categoryRepository).findById(99L);
        verifyNoInteractions(productRepository);
    }

    @Test
    void getAllProducts_shouldReturnPaginatedProductDtosSuccessfully() {

        // 1. ARRANGE
        Category electronics = Category.builder()
                .id(5L)
                .name("Electronics")
                .slug("electronics")
                .build();

        Product product1 = Product.builder()
                .id(101L)
                .name("Wireless Mouse")
                .description("Ergonomic 2.4GHz mouse")
                .price(new BigDecimal("1499.00"))
                .stockQuantity(25)
                .imageUrl("/uploads/products/mouse.png")
                .category(electronics)
                .build();

        Product product2 = Product.builder()
                .id(102L)
                .name("Mechanical Keyboard")
                .description("RGB hot-swappable keyboard")
                .price(new BigDecimal("4999.00"))
                .stockQuantity(12)
                .imageUrl(null)
                .category(electronics)
                .build();

        Pageable pageable = PageRequest.of(0, 2);
        Page<Product> productPage = new PageImpl<>(List.of(product1, product2), pageable, 5);
        when(productRepository.findAll(pageable))
                .thenReturn(productPage);

        // 2. ACT
        PageResponse<ProductResponseDto> response = productService.getAllProducts(pageable);

        // 3. ASSERT
        assertNotNull(response);
        assertEquals(2, response.getContent().size());
        assertEquals(0, response.getPageNumber());
        assertEquals(2, response.getPageSize());
        assertEquals(5L, response.getTotalElements());
        assertEquals(3, response.getTotalPages());
        assertTrue(response.isFirst());
        assertFalse(response.isLast());

        ProductResponseDto firstDto = response.getContent().get(0);
        assertEquals(101L, firstDto.getId());
        assertEquals("Wireless Mouse", firstDto.getName());
        assertEquals(0, new BigDecimal("1499.00").compareTo(firstDto.getPrice()));
        assertEquals(25, firstDto.getStockQuantity());
        assertEquals("/uploads/products/mouse.png", firstDto.getImageUrl());
        assertEquals(5L, firstDto.getCategory().getId());
        assertEquals("Electronics", firstDto.getCategory().getName());
        assertEquals("electronics", firstDto.getCategory().getSlug());

        ProductResponseDto secondDto = response.getContent().get(1);
        assertEquals(102L, secondDto.getId());
        assertEquals("Mechanical Keyboard", secondDto.getName());
        assertNull(secondDto.getImageUrl());

        verify(productRepository).findAll(pageable);
        verifyNoInteractions(categoryRepository, fileStorageService);
    }

    @Test
    void getAllProducts_whenNoProductsExist_shouldReturnEmptyPageResponse() {

        // 1. ARRANGE
        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> emptyPage = new PageImpl<>(List.of(), pageable, 0);

        when(productRepository.findAll(pageable))
                .thenReturn(emptyPage);

        // 2. ACT
        PageResponse<ProductResponseDto> response = productService.getAllProducts(pageable);

        // 3. ASSERT
        assertNotNull(response);
        assertTrue(response.getContent().isEmpty());
        assertEquals(0, response.getPageNumber());
        assertEquals(10, response.getPageSize());
        assertEquals(0L, response.getTotalElements());
        assertEquals(0, response.getTotalPages());
        assertTrue(response.isFirst());
        assertTrue(response.isLast());

        verify(productRepository).findAll(pageable);
        verifyNoInteractions(categoryRepository, fileStorageService);
    }

    @Test
    void getProductById_whenProductExists_shouldReturnProductResponseDto() {

        // 1. ARRANGE
        Long productId = 101L;

        Category category = Category.builder()
                .id(5L)
                .name("Electronics")
                .slug("electronics")
                .build();

        Product product = Product.builder()
                .id(productId)
                .name("Wireless Mouse")
                .description("Ergonomic 2.4GHz wireless mouse")
                .price(new BigDecimal("1499.00"))
                .stockQuantity(25)
                .imageUrl("/uploads/products/mouse.png")
                .category(category)
                .build();

        when(productRepository.findById(productId))
                .thenReturn(Optional.of(product));

        // 2. ACT
        ProductResponseDto response = productService.getProductById(productId);

        // 3. ASSERT
        assertNotNull(response);
        assertEquals(productId, response.getId());
        assertEquals("Wireless Mouse", response.getName());
        assertEquals("Ergonomic 2.4GHz wireless mouse", response.getDescription());
        assertEquals(0, new BigDecimal("1499.00").compareTo(response.getPrice()));
        assertEquals(25, response.getStockQuantity());
        assertEquals("/uploads/products/mouse.png", response.getImageUrl());

        assertNotNull(response.getCategory());
        assertEquals(5L, response.getCategory().getId());
        assertEquals("Electronics", response.getCategory().getName());
        assertEquals("electronics", response.getCategory().getSlug());

        verify(productRepository).findById(productId);
    }

    @Test
    void getProductById_whenProductDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE
        Long productId = 999L;

        when(productRepository.findById(productId))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> productService.getProductById(productId)
        );

        assertEquals(ErrorCode.PRODUCT_NOT_FOUND, exception.getErrorCode());
        assertEquals("Product not found with ID: 999", exception.getMessage());

        verify(productRepository).findById(productId);
    }

    @Test
    void getProductsByCategory_whenCategoryExists_shouldReturnPaginatedProductDtos() {

        // 1. ARRANGE
        Long categoryId = 5L;

        Category electronics = Category.builder()
                .id(categoryId)
                .name("Electronics")
                .slug("electronics")
                .build();

        Product product1 = Product.builder()
                .id(101L)
                .name("Wireless Mouse")
                .description("Ergonomic 2.4GHz mouse")
                .price(new BigDecimal("1499.00"))
                .stockQuantity(25)
                .imageUrl("/uploads/products/mouse.png")
                .category(electronics)
                .build();

        Product product2 = Product.builder()
                .id(102L)
                .name("Mechanical Keyboard")
                .description("RGB hot-swappable keyboard")
                .price(new BigDecimal("4999.00"))
                .stockQuantity(12)
                .imageUrl(null)
                .category(electronics)
                .build();

        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> productPage = new PageImpl<>(List.of(product1, product2), pageable, 2);

        when(categoryRepository.existsById(categoryId))
                .thenReturn(true);

        when(productRepository.findByCategoryId(categoryId, pageable))
                .thenReturn(productPage);

        // 2. ACT
        PageResponse<ProductResponseDto> response = productService.getProductsByCategory(categoryId, pageable);

        // 3. ASSERT
        assertNotNull(response);
        assertEquals(2, response.getContent().size());
        assertEquals(0, response.getPageNumber());
        assertEquals(10, response.getPageSize());
        assertEquals(2L, response.getTotalElements());
        assertEquals(1, response.getTotalPages());
        assertTrue(response.isFirst());
        assertTrue(response.isLast());

        ProductResponseDto firstDto = response.getContent().get(0);
        assertEquals(101L, firstDto.getId());
        assertEquals("Wireless Mouse", firstDto.getName());
        assertEquals(categoryId, firstDto.getCategory().getId());
        assertEquals("Electronics", firstDto.getCategory().getName());

        verify(categoryRepository).existsById(categoryId);
        verify(productRepository).findByCategoryId(categoryId, pageable);
    }

    @Test
    void getProductsByCategory_whenCategoryDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE
        Long categoryId = 99L;
        Pageable pageable = PageRequest.of(0, 10);

        when(categoryRepository.existsById(categoryId))
                .thenReturn(false);

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> productService.getProductsByCategory(categoryId, pageable)
        );

        assertEquals(ErrorCode.CATEGORY_NOT_FOUND, exception.getErrorCode());
        assertEquals("Category not found with ID: 99", exception.getMessage());

        verify(categoryRepository).existsById(categoryId);
        verifyNoInteractions(productRepository);
    }

    @Test
    void searchProducts_withValidKeyword_shouldTrimKeywordAndReturnMatchingProducts() {

        // 1. ARRANGE: Input has leading/trailing whitespace ("  mouse  ")
        String rawKeyword = "  mouse  ";
        String trimmedKeyword = "mouse";

        Category electronics = Category.builder()
                .id(5L)
                .name("Electronics")
                .slug("electronics")
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Wireless Mouse")
                .description("Ergonomic 2.4GHz mouse")
                .price(new BigDecimal("1499.00"))
                .stockQuantity(25)
                .imageUrl("/uploads/products/mouse.png")
                .category(electronics)
                .build();

        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> productPage = new PageImpl<>(List.of(product), pageable, 1);

        when(productRepository.searchProducts(trimmedKeyword, pageable))
                .thenReturn(productPage);

        // 2. ACT
        PageResponse<ProductResponseDto> response = productService.searchProducts(rawKeyword, pageable);

        // 3. ASSERT
        assertNotNull(response);
        assertEquals(1, response.getContent().size());
        assertEquals(1L, response.getTotalElements());
        assertEquals(101L, response.getContent().get(0).getId());
        assertEquals("Wireless Mouse", response.getContent().get(0).getName());
        assertEquals("Electronics", response.getContent().get(0).getCategory().getName());

        verify(productRepository).searchProducts(trimmedKeyword, pageable);
        verify(productRepository, never()).findAll(any(Pageable.class));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void searchProducts_whenKeywordIsNullOrBlank_shouldFallbackToGetAllProducts(String keyword) {

        // 1. ARRANGE
        Category electronics = Category.builder()
                .id(5L)
                .name("Electronics")
                .slug("electronics")
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Wireless Mouse")
                .description("Ergonomic 2.4GHz mouse")
                .price(new BigDecimal("1499.00"))
                .stockQuantity(25)
                .category(electronics)
                .build();

        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> productPage = new PageImpl<>(List.of(product), pageable, 1);

        when(productRepository.findAll(pageable))
                .thenReturn(productPage);

        // 2. ACT
        PageResponse<ProductResponseDto> response = productService.searchProducts(keyword, pageable);

        // 3. ASSERT
        assertNotNull(response);
        assertEquals(1, response.getContent().size());
        assertEquals(101L, response.getContent().get(0).getId());
        assertEquals("Wireless Mouse", response.getContent().get(0).getName());

        verify(productRepository).findAll(pageable);
        verify(productRepository, never()).searchProducts(any(), any());
    }

    @Test
    void updateProduct_whenProductAndCategoryExist_shouldUpdateAndReturnProductResponseDto() {

        // 1. ARRANGE
        Long productId = 101L;

        Category oldCategory = Category.builder()
                .id(5L)
                .name("Electronics")
                .slug("electronics")
                .build();

        Category newCategory = Category.builder()
                .id(8L)
                .name("Computer Accessories")
                .slug("computer-accessories")
                .build();

        Product existingProduct = Product.builder()
                .id(productId)
                .name("Old Wireless Mouse")
                .description("Basic mouse")
                .price(new BigDecimal("999.00"))
                .stockQuantity(10)
                .imageUrl("/uploads/products/mouse.png")
                .category(oldCategory)
                .build();

        ProductRequestDto updateRequest = new ProductRequestDto();
        updateRequest.setName("Pro Wireless Mouse");
        updateRequest.setDescription("Ergonomic 2.4GHz gaming mouse");
        updateRequest.setPrice(new BigDecimal("2499.00"));
        updateRequest.setStockQuantity(40);
        updateRequest.setCategoryId(8L);

        when(productRepository.findById(productId))
                .thenReturn(Optional.of(existingProduct));

        when(categoryRepository.findById(8L))
                .thenReturn(Optional.of(newCategory));

        when(productRepository.save(existingProduct))
                .thenReturn(existingProduct);

        // 2. ACT
        ProductResponseDto response = productService.updateProduct(productId, updateRequest);

        // 3. ASSERT
        assertNotNull(response);
        assertEquals(productId, response.getId());
        assertEquals("Pro Wireless Mouse", response.getName());
        assertEquals("Ergonomic 2.4GHz gaming mouse", response.getDescription());
        assertEquals(0, new BigDecimal("2499.00").compareTo(response.getPrice()));
        assertEquals(40, response.getStockQuantity());
        assertEquals("/uploads/products/mouse.png", response.getImageUrl());

        assertNotNull(response.getCategory());
        assertEquals(8L, response.getCategory().getId());
        assertEquals("Computer Accessories", response.getCategory().getName());
        assertEquals("computer-accessories", response.getCategory().getSlug());

        verify(productRepository).findById(productId);
        verify(categoryRepository).findById(8L);
        verify(productRepository).save(existingProduct);
        verifyNoInteractions(fileStorageService);
    }

    @Test
    void updateProduct_whenProductDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE
        Long productId = 999L;

        ProductRequestDto updateRequest = new ProductRequestDto();
        updateRequest.setName("Pro Wireless Mouse");
        updateRequest.setDescription("Ergonomic 2.4GHz gaming mouse");
        updateRequest.setPrice(new BigDecimal("2499.00"));
        updateRequest.setStockQuantity(40);
        updateRequest.setCategoryId(8L);

        when(productRepository.findById(productId))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> productService.updateProduct(productId, updateRequest)
        );

        assertEquals(ErrorCode.PRODUCT_NOT_FOUND, exception.getErrorCode());
        assertEquals("Product not found with ID: 999", exception.getMessage());

        verify(productRepository).findById(productId);
        verify(productRepository, never()).save(any());
        verifyNoInteractions(categoryRepository);
    }

    @Test
    void updateProduct_whenCategoryDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE
        Long productId = 101L;

        Category oldCategory = Category.builder()
                .id(5L)
                .name("Electronics")
                .slug("electronics")
                .build();

        Product existingProduct = Product.builder()
                .id(productId)
                .name("Old Wireless Mouse")
                .description("Basic mouse")
                .price(new BigDecimal("999.00"))
                .stockQuantity(10)
                .category(oldCategory)
                .build();

        ProductRequestDto updateRequest = new ProductRequestDto();
        updateRequest.setName("Pro Wireless Mouse");
        updateRequest.setDescription("Ergonomic 2.4GHz gaming mouse");
        updateRequest.setPrice(new BigDecimal("2499.00"));
        updateRequest.setStockQuantity(40);
        updateRequest.setCategoryId(99L);

        when(productRepository.findById(productId))
                .thenReturn(Optional.of(existingProduct));

        when(categoryRepository.findById(99L))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> productService.updateProduct(productId, updateRequest)
        );

        assertEquals(ErrorCode.CATEGORY_NOT_FOUND, exception.getErrorCode());
        assertEquals("Category not found with ID: 99", exception.getMessage());
        assertEquals("Old Wireless Mouse", existingProduct.getName());
        assertSame(oldCategory, existingProduct.getCategory());

        verify(productRepository).findById(productId);
        verify(categoryRepository).findById(99L);
        verify(productRepository, never()).save(any());
    }

    @Test
    void deleteProduct_whenProductExists_shouldDeleteProductSuccessfully() {

        // 1. ARRANGE
        Long productId = 101L;

        when(productRepository.existsById(productId))
                .thenReturn(true);

        // 2. ACT & ASSERT
        assertDoesNotThrow(() -> productService.deleteProduct(productId));

        verify(productRepository).existsById(productId);
        verify(productRepository).deleteById(productId);
        verifyNoInteractions(categoryRepository, fileStorageService);
    }

    @Test
    void deleteProduct_whenProductDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE
        Long productId = 999L;

        when(productRepository.existsById(productId))
                .thenReturn(false);

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> productService.deleteProduct(productId)
        );

        assertEquals(ErrorCode.PRODUCT_NOT_FOUND, exception.getErrorCode());
        assertEquals("Product not found with ID: 999", exception.getMessage());

        verify(productRepository).existsById(productId);
        verify(productRepository, never()).deleteById(any());
        verifyNoInteractions(categoryRepository, fileStorageService);
    }

    @Test
    void filterProducts_withCriteriaAndPageable_shouldReturnFilteredPaginatedProductDtos() {

        // 1. ARRANGE
        ProductFilterCriteriaDto criteria = ProductFilterCriteriaDto.builder()
                .keyword("mouse")
                .categoryId(5L)
                .minPrice(new BigDecimal("1000.00"))
                .maxPrice(new BigDecimal("3000.00"))
                .inStock(true)
                .build();

        Category electronics = Category.builder()
                .id(5L)
                .name("Electronics")
                .slug("electronics")
                .build();

        Product matchingProduct = Product.builder()
                .id(101L)
                .name("Wireless Mouse")
                .description("Ergonomic 2.4GHz mouse")
                .price(new BigDecimal("1499.00"))
                .stockQuantity(25)
                .imageUrl("/uploads/products/mouse.png")
                .category(electronics)
                .build();

        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> productPage = new PageImpl<>(List.of(matchingProduct), pageable, 1);

        when(productRepository.findAll(ArgumentMatchers.<Specification<Product>>any(), eq(pageable)))
                .thenReturn(productPage);

        // 2. ACT
        PageResponse<ProductResponseDto> response = productService.filterProducts(criteria, pageable);

        // 3. ASSERT
        assertNotNull(response);
        assertEquals(1, response.getContent().size());
        assertEquals(0, response.getPageNumber());
        assertEquals(10, response.getPageSize());
        assertEquals(1L, response.getTotalElements());
        assertEquals(1, response.getTotalPages());
        assertTrue(response.isFirst());
        assertTrue(response.isLast());

        ProductResponseDto dto = response.getContent().get(0);
        assertEquals(101L, dto.getId());
        assertEquals("Wireless Mouse", dto.getName());
        assertEquals(0, new BigDecimal("1499.00").compareTo(dto.getPrice()));
        assertEquals(25, dto.getStockQuantity());
        assertEquals("/uploads/products/mouse.png", dto.getImageUrl());
        assertEquals(5L, dto.getCategory().getId());
        assertEquals("Electronics", dto.getCategory().getName());

        verify(productRepository).findAll(ArgumentMatchers.<Specification<Product>>any(), eq(pageable));
        verifyNoInteractions(categoryRepository, fileStorageService);
    }

    @Test
    void uploadProductImage_whenProductDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE
        Long productId = 999L;
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "mouse.png",
                "image/png",
                "fake-image-bytes".getBytes()
        );

        when(productRepository.findById(productId))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> productService.uploadProductImage(productId, file)
        );

        assertEquals(ErrorCode.PRODUCT_NOT_FOUND, exception.getErrorCode());
        assertEquals("Product not found with ID: 999", exception.getMessage());

        verify(productRepository).findById(productId);
        verify(productRepository, never()).save(any());
        verifyNoInteractions(fileStorageService);
    }

    @Test
    void uploadProductImage_whenTransactionSynchronizationNotActive_shouldDeleteStoredFileAndThrowException() {

        // 1. ARRANGE
        Long productId = 101L;

        Category category = Category.builder()
                .id(5L)
                .name("Electronics")
                .slug("electronics")
                .build();

        Product existingProduct = Product.builder()
                .id(productId)
                .name("Wireless Mouse")
                .price(new BigDecimal("1499.00"))
                .stockQuantity(25)
                .category(category)
                .build();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "mouse.png",
                "image/png",
                "fake-image-bytes".getBytes()
        );

        when(productRepository.findById(productId))
                .thenReturn(Optional.of(existingProduct));

        when(fileStorageService.storeFile(file))
                .thenReturn("uuid-mouse.png");

        // 2. ACT & ASSERT
        // Note: In plain Mockito unit tests, TransactionSynchronizationManager.isSynchronizationActive() is false by default
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> productService.uploadProductImage(productId, file)
        );

        assertEquals("No active transaction synchronization available", exception.getMessage());

        verify(productRepository).findById(productId);
        verify(fileStorageService).storeFile(file);
        verify(fileStorageService).deleteFile("uuid-mouse.png");
        verify(productRepository, never()).save(any());
    }

    @Test
    void uploadProductImage_whenProductHasNoPreviousImage_shouldSaveUrlAndNotDeleteAnyFileOnCommit() {

        // 1. ARRANGE
        Long productId = 101L;

        Category category = Category.builder()
                .id(5L)
                .name("Electronics")
                .slug("electronics")
                .build();

        Product existingProduct = Product.builder()
                .id(productId)
                .name("Wireless Mouse")
                .price(new BigDecimal("1499.00"))
                .stockQuantity(25)
                .imageUrl(null)
                .category(category)
                .build();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "mouse.png",
                "image/png",
                "fake-image-bytes".getBytes()
        );

        when(productRepository.findById(productId))
                .thenReturn(Optional.of(existingProduct));

        when(fileStorageService.storeFile(file))
                .thenReturn("uuid-mouse.png");

        when(productRepository.save(existingProduct))
                .thenReturn(existingProduct);

        TransactionSynchronizationManager.initSynchronization();
        try {
            // 2. ACT
            ProductResponseDto response = productService.uploadProductImage(productId, file);

            // Simulate Spring committing the transaction
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
                sync.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            }

            // 3. ASSERT
            assertNotNull(response);
            assertEquals(productId, response.getId());
            assertEquals("/uploads/products/uuid-mouse.png", response.getImageUrl());
            assertEquals("/uploads/products/uuid-mouse.png", existingProduct.getImageUrl());

            verify(productRepository).findById(productId);
            verify(fileStorageService).storeFile(file);
            verify(productRepository).save(existingProduct);
            verify(fileStorageService, never()).deleteFile(any());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void uploadProductImage_whenProductHasExistingImage_shouldDeleteOldFileAfterCommit() {

        // 1. ARRANGE
        Long productId = 101L;

        Category category = Category.builder()
                .id(5L)
                .name("Electronics")
                .slug("electronics")
                .build();

        Product existingProduct = Product.builder()
                .id(productId)
                .name("Wireless Mouse")
                .price(new BigDecimal("1499.00"))
                .stockQuantity(25)
                .imageUrl("/uploads/products/old-mouse.png")
                .category(category)
                .build();

        MockMultipartFile newFile = new MockMultipartFile(
                "file",
                "new-mouse.png",
                "image/png",
                "new-image-bytes".getBytes()
        );

        when(productRepository.findById(productId))
                .thenReturn(Optional.of(existingProduct));

        when(fileStorageService.storeFile(newFile))
                .thenReturn("uuid-new-mouse.png");

        when(productRepository.save(existingProduct))
                .thenReturn(existingProduct);

        TransactionSynchronizationManager.initSynchronization();
        try {
            // 2. ACT
            ProductResponseDto response = productService.uploadProductImage(productId, newFile);

            // Old file MUST NOT be deleted before transaction commits
            verify(fileStorageService, never()).deleteFile(any());

            // Simulate Spring committing the transaction
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
                sync.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            }

            // 3. ASSERT
            assertNotNull(response);
            assertEquals(productId, response.getId());
            assertEquals("/uploads/products/uuid-new-mouse.png", response.getImageUrl());
            assertEquals("/uploads/products/uuid-new-mouse.png", existingProduct.getImageUrl());

            verify(productRepository).findById(productId);
            verify(fileStorageService).storeFile(newFile);
            verify(productRepository).save(existingProduct);
            verify(fileStorageService).deleteFile("old-mouse.png");
            verify(fileStorageService, never()).deleteFile("uuid-new-mouse.png");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void uploadProductImage_whenDatabaseSaveFailsAndRollsBack_shouldDeleteNewFileAndKeepOldFile() {

        // 1. ARRANGE
        Long productId = 101L;

        Category category = Category.builder()
                .id(5L)
                .name("Electronics")
                .slug("electronics")
                .build();

        Product existingProduct = Product.builder()
                .id(productId)
                .name("Wireless Mouse")
                .price(new BigDecimal("1499.00"))
                .stockQuantity(25)
                .imageUrl("/uploads/products/old-mouse.png")
                .category(category)
                .build();

        MockMultipartFile newFile = new MockMultipartFile(
                "file",
                "new-mouse.png",
                "image/png",
                "new-image-bytes".getBytes()
        );

        when(productRepository.findById(productId))
                .thenReturn(Optional.of(existingProduct));

        when(fileStorageService.storeFile(newFile))
                .thenReturn("uuid-new-mouse.png");

        when(productRepository.save(existingProduct))
                .thenThrow(new RuntimeException("Database connection failed"));

        TransactionSynchronizationManager.initSynchronization();
        try {
            // 2. ACT & ASSERT
            RuntimeException exception = assertThrows(
                    RuntimeException.class,
                    () -> productService.uploadProductImage(productId, newFile)
            );

            assertEquals("Database connection failed", exception.getMessage());

            // Simulate Spring rolling back the transaction (afterCommit is NOT called)
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }

            verify(productRepository).findById(productId);
            verify(fileStorageService).storeFile(newFile);
            verify(productRepository).save(existingProduct);
            verify(fileStorageService).deleteFile("uuid-new-mouse.png");
            verify(fileStorageService, never()).deleteFile("old-mouse.png");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

}























