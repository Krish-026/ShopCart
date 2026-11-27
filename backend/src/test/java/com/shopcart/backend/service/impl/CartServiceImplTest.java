package com.shopcart.backend.service.impl;

import com.shopcart.backend.dto.CartItemRequestDto;
import com.shopcart.backend.dto.CartResponseDto;
import com.shopcart.backend.entity.Cart;
import com.shopcart.backend.entity.CartItem;
import com.shopcart.backend.entity.Product;
import com.shopcart.backend.entity.User;
import com.shopcart.backend.exception.ErrorCode;
import com.shopcart.backend.exception.ResourceNotFoundException;
import com.shopcart.backend.repository.CartRepository;
import com.shopcart.backend.repository.ProductRepository;
import com.shopcart.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class CartServiceImplTest {

    @Mock
    private CartRepository cartRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CartServiceImpl cartService;

    @Test
    void getCart_shouldReturnExistingCart_whenCartExists() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email("john@example.com")
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(10)
                .build();

        CartItem cartItem = CartItem.builder()
                .id(1001L)
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>(List.of(cartItem)))
                .totalPrice(new BigDecimal("100000.00"))
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        // Act
        CartResponseDto response = cartService.getCart(userEmail);

        // Assert
        assertNotNull(response);
        assertEquals(10L, response.getId());
        assertEquals(1, response.getItems().size());
        assertEquals(101L, response.getItems().get(0).getProductId());
        assertEquals("Laptop", response.getItems().get(0).getProductName());
        assertEquals(2, response.getItems().get(0).getQuantity());

        assertEquals(2, response.getTotalItems());
        assertEquals(new BigDecimal("100000.00"), response.getTotalPrice());

        verify(userRepository).findByEmail(userEmail);
        verify(cartRepository).findByUserId(1L);
        verify(cartRepository, never()).save(any(Cart.class));
    }


    @Test
    void getCart_shouldCreateNewCart_whenCartDoesNotExist() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.empty());

        when(cartRepository.save(any(Cart.class)))
                .thenAnswer(invocation -> {
                    Cart savedCart = invocation.getArgument(0);
                    savedCart.setId(10L);
                    return savedCart;
                });

        // Act
        CartResponseDto response = cartService.getCart(userEmail);

        // Assert
        assertNotNull(response);
        assertNotNull(response.getId());
        assertTrue(response.getItems().isEmpty());
        assertEquals(0, response.getTotalItems());
        assertEquals(BigDecimal.ZERO, response.getTotalPrice());

        verify(userRepository).findByEmail(userEmail);
        verify(cartRepository).findByUserId(1L);

        ArgumentCaptor<Cart> cartCaptor = ArgumentCaptor.forClass(Cart.class);

        verify(cartRepository).save(cartCaptor.capture());

        Cart savedCart = cartCaptor.getValue();

        assertEquals(user, savedCart.getUser());
        assertTrue(savedCart.getCartItems().isEmpty());
        assertEquals(BigDecimal.ZERO, savedCart.getTotalPrice());
    }

    @Test
    void getCart_shouldThrowException_whenUserDoesNotExist() {
        // Arrange
        String userEmail = "john@example.com";

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(ResourceNotFoundException.class,
                () -> cartService.getCart(userEmail));

        verify(userRepository).findByEmail(userEmail);
        verifyNoInteractions(cartRepository);
    }

    @Test
    void addItemToCart_shouldAddNewProduct_whenProductNotAlreadyInCart() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(10L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(10)
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>())
                .totalPrice(BigDecimal.ZERO)
                .build();

        CartItemRequestDto request = new CartItemRequestDto();
        request.setProductId(10L);
        request.setQuantity(2);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(productRepository.findById(10L))
                .thenReturn(Optional.of(product));

        when(cartRepository.save(any(Cart.class)))
                .thenAnswer(invocationOnMock -> invocationOnMock.getArgument(0));

        // Act
        CartResponseDto response = cartService.addItemToCart(userEmail, request);

        // Assert
        assertNotNull(response);
        assertEquals(10L, response.getId());
        assertEquals(1, response.getItems().size());

        assertEquals(10L, response.getItems().get(0).getProductId());
        assertEquals("Laptop", response.getItems().get(0).getProductName());
        assertEquals(2, response.getItems().get(0).getQuantity());
        assertEquals(new BigDecimal("50000.00"),
                response.getItems().get(0).getUnitPrice());
        assertEquals(new BigDecimal("100000.00"),
                response.getItems().get(0).getSubTotal());

        assertEquals(2, response.getTotalItems());
        assertEquals(new BigDecimal("100000.00"), response.getTotalPrice());

        verify(cartRepository).save(any(Cart.class));
    }

    @Test
    void addItemToCart_shouldIncreaseQuantity_whenProductAlreadyInCart() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(10L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(10)
                .build();

        CartItem existingItem = CartItem.builder()
                .id(1001L)
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>(List.of(existingItem)))
                .totalPrice(BigDecimal.ZERO)
                .build();

        CartItemRequestDto request = new CartItemRequestDto();
        request.setProductId(10L);
        request.setQuantity(3);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(productRepository.findById(10L))
                .thenReturn(Optional.of(product));

        when(cartRepository.save(any(Cart.class)))
                .thenAnswer(invocationOnMock -> invocationOnMock.getArgument(0));

        // Act
        CartResponseDto response = cartService.addItemToCart(userEmail, request);

        // Assert
        assertNotNull(response);
        assertEquals(1, response.getItems().size());

        assertEquals(5, response.getItems().get(0).getQuantity());
        assertEquals(new BigDecimal("250000.00"),
                response.getItems().get(0).getSubTotal());

        assertEquals(5, response.getTotalItems());
        assertEquals(new BigDecimal("250000.00"), response.getTotalPrice());

        verify(cartRepository).save(any(Cart.class));
    }

    @Test
    void addItemToCart_shouldThrowException_whenProductDoesNotExist() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>())
                .totalPrice(BigDecimal.ZERO)
                .build();

        CartItemRequestDto request = new CartItemRequestDto();
        request.setProductId(101L);
        request.setQuantity(2);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(productRepository.findById(101L))
                .thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(ResourceNotFoundException.class,
                () -> cartService.addItemToCart(userEmail, request));

        verify(productRepository).findById(101L);
        verify(cartRepository, never()).save(any(Cart.class));
    }

    @Test
    void addItemToCart_shouldThrowException_whenRequestedQuantityExceedsStock() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(5)
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>())
                .totalPrice(BigDecimal.ZERO)
                .build();

        CartItemRequestDto request = new CartItemRequestDto();
        request.setProductId(101L);
        request.setQuantity(6);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(productRepository.findById(101L))
                .thenReturn(Optional.of(product));

        // Act & Assert
        assertThrows(ResourceNotFoundException.class,
                () -> cartService.addItemToCart(userEmail, request));

        verify(cartRepository, never()).save(any(Cart.class));
    }

    @Test
    void addItemToCart_shouldThrowException_whenCombinedQuantityExceedsStock() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(5)
                .build();

        CartItem existingItem = CartItem.builder()
                .id(1001L)
                .product(product)
                .quantity(4)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("200000.00"))
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>(List.of(existingItem)))
                .totalPrice(new BigDecimal("200000.00"))
                .build();

        CartItemRequestDto request = new CartItemRequestDto();
        request.setProductId(101L);
        request.setQuantity(2);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(productRepository.findById(101L))
                .thenReturn(Optional.of(product));

        // Act & Assert
        assertThrows(ResourceNotFoundException.class,
                () -> cartService.addItemToCart(userEmail, request));

        verify(cartRepository, never()).save(any(Cart.class));
    }

    @Test
    void addItemToCart_shouldThrowException_whenUserDoesNotExist() {

        // Arrange
        String userEmail = "john@example.com";

        CartItemRequestDto request = new CartItemRequestDto();
        request.setProductId(101L);
        request.setQuantity(2);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(ResourceNotFoundException.class,
                () -> cartService.addItemToCart(userEmail, request));

        verify(userRepository).findByEmail(userEmail);
        verifyNoInteractions(cartRepository, productRepository);
    }

    @Test
    void updateItemQuantity_shouldUpdateQuantityAndSubtotal() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(10)
                .build();

        CartItem item = CartItem.builder()
                .id(1001L)
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>(List.of(item)))
                .totalPrice(new BigDecimal("100000.00"))
                .build();

        when(userRepository.findByEmail((userEmail)))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(cartRepository.save(any(Cart.class)))
                .thenAnswer(invocationOnMock -> invocationOnMock.getArgument(0));

        // Act
        CartResponseDto response = cartService.updateItemQuantity(userEmail, 1001L, 4);

        // Assert
        assertNotNull(response);
        assertEquals(1, response.getItems().size());
        assertEquals(4, response.getItems().get(0).getQuantity());

        assertEquals(new BigDecimal("200000.00"), response.getItems().get(0).getSubTotal());
        assertEquals(4, response.getTotalItems());
        assertEquals(new BigDecimal("200000.00"), response.getTotalPrice());

        verify(cartRepository).save(any(Cart.class));
    }

    @Test
    void updateItemQuantity_shouldRemoveItem_whenQuantityIsZero() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(10)
                .build();

        CartItem item = CartItem.builder()
                .id(1001L)
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>(List.of(item)))
                .totalPrice(new BigDecimal("100000.00"))
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(cartRepository.save(any(Cart.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        CartResponseDto response =
                cartService.updateItemQuantity(userEmail, 1001L, 0);

        // Assert
        assertNotNull(response);
        assertTrue(response.getItems().isEmpty());
        assertEquals(0, response.getTotalItems());
        assertEquals(BigDecimal.ZERO, response.getTotalPrice());

        verify(cartRepository).save(any(Cart.class));
    }

    @Test
    void updateItemQuantity_shouldRemoveItem_whenQuantityIsNegative() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(10)
                .build();

        CartItem item = CartItem.builder()
                .id(1001L)
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>(List.of(item)))
                .totalPrice(new BigDecimal("100000.00"))
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(cartRepository.save(any(Cart.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        CartResponseDto response =
                cartService.updateItemQuantity(userEmail, 1001L, -3);

        // Assert
        assertNotNull(response);
        assertTrue(response.getItems().isEmpty());
        assertEquals(0, response.getTotalItems());
        assertEquals(BigDecimal.ZERO, response.getTotalPrice());

        verify(cartRepository).save(any(Cart.class));
    }

    @Test
    void updateItemQuantity_shouldThrowException_whenItemDoesNotExist() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>())
                .totalPrice(BigDecimal.ZERO)
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        // Act & Assert
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> cartService.updateItemQuantity(userEmail, 9999L, 4)
        );

        assertEquals(ErrorCode.INVALID_INPUT, exception.getErrorCode());

        verify(cartRepository, never()).save(any(Cart.class));
    }

    @Test
    void updateItemQuantity_shouldThrowException_whenQuantityExceedsStock() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(3)
                .build();

        CartItem item = CartItem.builder()
                .id(1001L)
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>(List.of(item)))
                .totalPrice(new BigDecimal("100000.00"))
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        // Act & Assert
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> cartService.updateItemQuantity(userEmail, 1001L, 4)
        );

        assertEquals(ErrorCode.INSUFFICIENT_STOCK, exception.getErrorCode());

        verify(cartRepository, never()).save(any(Cart.class));
    }

    @Test
    void removeItemFromCart_shouldRemoveItemSuccessfully() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(10)
                .build();

        CartItem item = CartItem.builder()
                .id(1001L)
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>(List.of(item)))
                .totalPrice(new BigDecimal("100000.00"))
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(cartRepository.save(any(Cart.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        CartResponseDto response =
                cartService.removeItemFromCart(userEmail, 1001L);

        // Assert
        assertNotNull(response);
        assertTrue(response.getItems().isEmpty());
        assertEquals(0, response.getTotalItems());
        assertEquals(BigDecimal.ZERO, response.getTotalPrice());

        verify(cartRepository).save(any(Cart.class));
    }

    @Test
    void removeItemFromCart_shouldThrowException_whenItemDoesNotExist() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>())
                .totalPrice(BigDecimal.ZERO)
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        // Act & Assert
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> cartService.removeItemFromCart(userEmail, 9999L)
        );

        assertEquals(ErrorCode.INVALID_INPUT, exception.getErrorCode());

        verify(cartRepository, never()).save(any(Cart.class));
    }

    @Test
    void clearCart_shouldRemoveAllItems_whenCartIsPopulated() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(10)
                .build();

        CartItem item = CartItem.builder()
                .id(1001L)
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>(List.of(item)))
                .totalPrice(new BigDecimal("100000.00"))
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(cartRepository.save(any(Cart.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        cartService.clearCart(userEmail);

        // Assert
        assertTrue(cart.getCartItems().isEmpty());
        assertEquals(BigDecimal.ZERO, cart.getTotalPrice());

        verify(cartRepository).save(any(Cart.class));
    }

    @Test
    void clearCart_shouldSaveCart_whenCartIsAlreadyEmpty() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>())
                .totalPrice(BigDecimal.ZERO)
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(cartRepository.save(any(Cart.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        cartService.clearCart(userEmail);

        // Assert
        assertTrue(cart.getCartItems().isEmpty());
        assertEquals(BigDecimal.ZERO, cart.getTotalPrice());

        verify(cartRepository).save(any(Cart.class));
    }

    @Test
    void clearCart_shouldThrowException_whenUserDoesNotExist() {

        // Arrange
        String userEmail = "john@example.com";

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.empty());

        // Act & Assert
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> cartService.clearCart(userEmail)
        );

        assertEquals(
                ErrorCode.UNAUTHORIZED_ACCESS,
                exception.getErrorCode()
        );

        verify(userRepository).findByEmail(userEmail);
        verifyNoInteractions(cartRepository);
    }

    @Test
    void addItemToCart_shouldRecalculateTotal_whenMultipleProductsAreAdded() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>())
                .totalPrice(BigDecimal.ZERO)
                .build();

        Product laptop = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(10)
                .build();

        Product mouse = Product.builder()
                .id(102L)
                .name("Mouse")
                .price(new BigDecimal("5000.00"))
                .stockQuantity(10)
                .build();

        CartItemRequestDto laptopRequest = new CartItemRequestDto();
        laptopRequest.setProductId(101L);
        laptopRequest.setQuantity(2);

        CartItemRequestDto mouseRequest = new CartItemRequestDto();
        mouseRequest.setProductId(102L);
        mouseRequest.setQuantity(2);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(productRepository.findById(101L))
                .thenReturn(Optional.of(laptop));

        when(productRepository.findById(102L))
                .thenReturn(Optional.of(mouse));

        when(cartRepository.save(any(Cart.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        cartService.addItemToCart(userEmail, laptopRequest);
        CartResponseDto response =
                cartService.addItemToCart(userEmail, mouseRequest);

        // Assert
        assertNotNull(response);
        assertEquals(2, response.getItems().size());

        assertEquals(
                new BigDecimal("110000.00"),
                response.getTotalPrice()
        );

        verify(cartRepository, times(2)).save(any(Cart.class));
    }

    @Test
    void getCart_shouldReturnTotalQuantity_notDistinctProductCount() {

        // Arrange
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product laptop = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(10)
                .build();

        Product mouse = Product.builder()
                .id(102L)
                .name("Mouse")
                .price(new BigDecimal("5000.00"))
                .stockQuantity(10)
                .build();

        CartItem laptopItem = CartItem.builder()
                .id(1001L)
                .product(laptop)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        CartItem mouseItem = CartItem.builder()
                .id(1002L)
                .product(mouse)
                .quantity(3)
                .unitPrice(new BigDecimal("5000.00"))
                .subTotal(new BigDecimal("15000.00"))
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>(List.of(laptopItem, mouseItem)))
                .totalPrice(new BigDecimal("115000.00"))
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        // Act
        CartResponseDto response = cartService.getCart(userEmail);

        // Assert
        assertNotNull(response);
        assertEquals(2, response.getItems().size());
        assertEquals(5, response.getTotalItems());

        assertEquals(
                new BigDecimal("115000.00"),
                response.getTotalPrice()
        );
    }

}
