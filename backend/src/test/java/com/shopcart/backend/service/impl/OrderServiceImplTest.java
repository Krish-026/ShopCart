package com.shopcart.backend.service.impl;

import com.shopcart.backend.dto.OrderCheckoutRequestDto;
import com.shopcart.backend.dto.OrderItemResponseDto;
import com.shopcart.backend.dto.OrderResponseDto;
import com.shopcart.backend.dto.OrderStatusUpdateDto;
import com.shopcart.backend.entity.*;
import com.shopcart.backend.exception.BadRequestException;
import com.shopcart.backend.exception.ErrorCode;
import com.shopcart.backend.exception.ResourceNotFoundException;
import com.shopcart.backend.repository.*;
import com.shopcart.backend.response.PageResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class OrderServiceImplTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private CartRepository cartRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AddressRepository addressRepository;

    @InjectMocks
    private OrderServiceImpl orderService;

    @Test
    void checkout_shouldCreateOrderAndClearCartSuccessfully() {
        // 1. ARRANGE: Set up test inputs, entities, and mock repository behavior

        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Address address = Address.builder()
                .id(20L)
                .user(user)
                .fullName("John Doe")
                .phoneNumber("9876543210")
                .streetAddress("123 Main Street")
                .city("Bengaluru")
                .state("Karnataka")
                .postalCode("560001")
                .country("India")
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(10)
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>())
                .totalPrice(new BigDecimal("100000.00"))
                .build();

        CartItem cartItem = CartItem.builder()
                .id(1L)
                .cart(cart)
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        cart.getCartItems().add(cartItem);

        OrderCheckoutRequestDto request = new OrderCheckoutRequestDto();
        request.setAddressId(20L);

        // Stubbing
        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(addressRepository.findByIdAndUserId(20L, 1L))
                .thenReturn(Optional.of(address));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(productRepository.findByIdWithLock(101L))
                .thenReturn(Optional.of(product));

        // Simulate JPA assigning an auto-generated ID upon saving the Order
        when(orderRepository.save(any(Order.class)))
                .thenAnswer(invocationOnMock -> {
                    Order savedOrder = invocationOnMock.getArgument(0);
                    savedOrder.setId(500L);
                    return savedOrder;
                });

        // 2. Act: Execute the real service method under test
        OrderResponseDto response = orderService.checkout(userEmail, request);

        // 3. Assert: Verify returned DTO, side effects on entities, and repository saves
        assertNotNull(response);
        assertEquals(500L, response.getId());
        assertEquals(1L, response.getUserId());
        assertEquals(userEmail, response.getUserEmail());
        assertEquals(OrderStatus.PENDING, response.getOrderStatus());
        assertEquals(0, new BigDecimal("100000.00").compareTo(response.getTotalAmount()));
        assertEquals(
                "John Doe, 123 Main Street, Bengaluru, Karnataka - 560001, India | Phone: 9876543210",
                response.getShippingAddress()
        );

        // Verify mapped OrderItem details
        assertEquals(1, response.getOrderItems().size());
        OrderItemResponseDto itemResponse = response.getOrderItems().get(0);
        assertEquals(101L, itemResponse.getProductId());
        assertEquals("Laptop", itemResponse.getProductName());
        assertEquals(2, itemResponse.getQuantity());
        assertEquals(0, new BigDecimal("50000.00").compareTo(itemResponse.getUnitPrice()));
        assertEquals(0, new BigDecimal("100000.00").compareTo(((OrderItemResponseDto) itemResponse).getSubTotal()));

        // Verify inventory deduction (10 - 2 = 8) and cart cleanup
        assertEquals(8, product.getStockQuantity());
        assertTrue(cart.getCartItems().isEmpty());
        assertEquals(0, BigDecimal.ZERO.compareTo(cart.getTotalPrice()));

        // Verify persistence calls happened
        verify(productRepository).save(product);
        verify(orderRepository).save(any(Order.class));
        verify(cartRepository).save(cart);

    }

    @Test
    void checkout_withMultipleProducts_shouldCreateAllOrderItemsAndCalculateTotalCorrectly() {

        // 1. ARRANGE: Set up user, address, two distinct products, and a cart containing both
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Address address = Address.builder()
                .id(20L)
                .user(user)
                .fullName("John Doe")
                .phoneNumber("9876543210")
                .streetAddress("123 Main Street")
                .city("Bengaluru")
                .state("Karnataka")
                .postalCode("560001")
                .country("India")
                .build();

        Product laptop = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(10)
                .build();

        Product mouse = Product.builder()
                .id(102L)
                .name("Wireless Mouse")
                .price(new BigDecimal("1500.00"))
                .stockQuantity(25)
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>())
                .totalPrice(new BigDecimal("103000.00"))
                .build();

        CartItem laptopItem = CartItem.builder()
                .id(1L)
                .cart(cart)
                .product(laptop)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        CartItem mouseItem = CartItem.builder()
                .id(2L)
                .cart(cart)
                .product(mouse)
                .quantity(2)
                .unitPrice(new BigDecimal("1500.00"))
                .subTotal(new BigDecimal("3000.00"))
                .build();

        cart.getCartItems().add(laptopItem);
        cart.getCartItems().add(mouseItem);

        OrderCheckoutRequestDto request = new OrderCheckoutRequestDto();
        request.setAddressId(20L);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(addressRepository.findByIdAndUserId(20L, 1L))
                .thenReturn(Optional.of(address));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(productRepository.findByIdWithLock(101L))
                .thenReturn(Optional.of(laptop));

        when(productRepository.findByIdWithLock(102L))
                .thenReturn(Optional.of(mouse));

        when(orderRepository.save(any(Order.class)))
                .thenAnswer(invocation -> {
                    Order savedOrder = invocation.getArgument(0);
                    savedOrder.setId(501L);
                    return savedOrder;
                });

        // 2. ACT: Execute checkout with two items in the cart
        OrderResponseDto response = orderService.checkout(userEmail, request);

        // 3. ASSERT: Verify summed totalAmount, both OrderItems, and stock deductions
        assertNotNull(response);
        assertEquals(501L, response.getId());
        assertEquals(OrderStatus.PENDING, response.getOrderStatus());
        assertEquals(0, new BigDecimal("103000.00").compareTo(response.getTotalAmount()));
        assertEquals(2, response.getOrderItems().size());

        // First OrderItem (Laptop)
        OrderItemResponseDto firstItem = response.getOrderItems().get(0);
        assertEquals(101L, firstItem.getProductId());
        assertEquals("Laptop", firstItem.getProductName());
        assertEquals(2, firstItem.getQuantity());
        assertEquals(0, new BigDecimal("50000.00").compareTo(firstItem.getUnitPrice()));
        assertEquals(0, new BigDecimal("100000.00").compareTo(firstItem.getSubTotal()));

        // Second OrderItem (Wireless Mouse)
        OrderItemResponseDto secondItem = response.getOrderItems().get(1);
        assertEquals(102L, secondItem.getProductId());
        assertEquals("Wireless Mouse", secondItem.getProductName());
        assertEquals(2, secondItem.getQuantity());
        assertEquals(0, new BigDecimal("1500.00").compareTo(secondItem.getUnitPrice()));
        assertEquals(0, new BigDecimal("3000.00").compareTo(secondItem.getSubTotal()));

        // Verify independent stock updates (10 - 2 = 8, 25 - 2 = 23) and cleared cart
        assertEquals(8, laptop.getStockQuantity());
        assertEquals(23, mouse.getStockQuantity());
        assertTrue(cart.getCartItems().isEmpty());
        assertEquals(0, BigDecimal.ZERO.compareTo(cart.getTotalPrice()));

        // Verify each product and the order/cart were persisted
        verify(productRepository).save(laptop);
        verify(productRepository).save(mouse);
        verify(orderRepository).save(any(Order.class));
        verify(cartRepository).save(cart);
    }

    @Test
    void checkout_whenUserDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE: Stub userRepository to return empty for an unknown email
        String userEmail = "missing@example.com";

        OrderCheckoutRequestDto request = new OrderCheckoutRequestDto();
        request.setAddressId(20L);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT: Verify ResourceNotFoundException is thrown with exact ErrorCode and message
        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class,
                () -> orderService.checkout(userEmail, request));

        assertEquals(ErrorCode.UNAUTHORIZED_ACCESS, exception.getErrorCode());
        assertEquals("User not found", exception.getMessage());

        // Verify userRepository was queried, and execution stopped immediately after
        verify(userRepository).findByEmail(userEmail);
        verifyNoInteractions(addressRepository, cartRepository, productRepository, orderRepository);
    }

    @Test
    void checkout_whenAddressNotFoundOrBelongsToAnotherUser_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE: User exists, but addressRepository returns empty for (addressId, userId)
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        OrderCheckoutRequestDto request = new OrderCheckoutRequestDto();
        request.setAddressId(99L);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(addressRepository.findByIdAndUserId(99L, 1L))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT: Verify ResourceNotFoundException is thrown and downstream repos are untouched
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> orderService.checkout(userEmail, request)
        );

        assertEquals(ErrorCode.INVALID_INPUT, exception.getErrorCode());
        assertEquals("Address not found or does not belong to user", exception.getMessage());

        verify(userRepository).findByEmail(userEmail);
        verify(addressRepository).findByIdAndUserId(99L, 1L);
        verifyNoInteractions(cartRepository, productRepository, orderRepository);
    }

    @Test
    void checkout_whenCartDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE: User and address exist, but cartRepository returns empty
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Address address = Address.builder()
                .id(20L)
                .user(user)
                .fullName("John Doe")
                .phoneNumber("9876543210")
                .streetAddress("123 Main Street")
                .city("Bengaluru")
                .state("Karnataka")
                .postalCode("560001")
                .country("India")
                .build();

        OrderCheckoutRequestDto request = new OrderCheckoutRequestDto();
        request.setAddressId(20L);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(addressRepository.findByIdAndUserId(20L, 1L))
                .thenReturn(Optional.of(address));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT: Verify ResourceNotFoundException is thrown and product/order repos are untouched
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> orderService.checkout(userEmail, request)
        );

        assertEquals(ErrorCode.INVALID_INPUT, exception.getErrorCode());
        assertEquals("Cart is empty. Add items before checkout", exception.getMessage());

        verify(userRepository).findByEmail(userEmail);
        verify(addressRepository).findByIdAndUserId(20L, 1L);
        verify(cartRepository).findByUserId(1L);
        verifyNoInteractions(productRepository, orderRepository);
    }

    @Test
    void checkout_whenProductDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE: User, address, and cart exist, but productRepository returns empty when locking product
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Address address = Address.builder()
                .id(20L)
                .user(user)
                .fullName("John Doe")
                .phoneNumber("9876543210")
                .streetAddress("123 Main Street")
                .city("Bengaluru")
                .state("Karnataka")
                .postalCode("560001")
                .country("India")
                .build();

        Product deletedProduct = Product.builder()
                .id(101L)
                .name("Discontinued Laptop")
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>())
                .totalPrice(new BigDecimal("50000.00"))
                .build();

        CartItem cartItem = CartItem.builder()
                .id(1L)
                .cart(cart)
                .product(deletedProduct)
                .quantity(1)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("50000.00"))
                .build();

        cart.getCartItems().add(cartItem);

        OrderCheckoutRequestDto request = new OrderCheckoutRequestDto();
        request.setAddressId(20L);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(addressRepository.findByIdAndUserId(20L, 1L))
                .thenReturn(Optional.of(address));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(productRepository.findByIdWithLock(101L))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT: Verify ResourceNotFoundException with PRODUCT_NOT_FOUND
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> orderService.checkout(userEmail, request)
        );

        assertEquals(ErrorCode.PRODUCT_NOT_FOUND, exception.getErrorCode());
        assertEquals("Product not found with ID: 101", exception.getMessage());

        verify(productRepository).findByIdWithLock(101L);
        verify(productRepository, never()).save(any());
        verify(cartRepository, never()).save(any());
        verifyNoInteractions(orderRepository);
    }

    @Test
    void checkout_whenProductHasInsufficientStock_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE: Product exists with stockQuantity = 2, while cartItem requests quantity = 5
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Address address = Address.builder()
                .id(20L)
                .user(user)
                .fullName("John Doe")
                .phoneNumber("9876543210")
                .streetAddress("123 Main Street")
                .city("Bengaluru")
                .state("Karnataka")
                .postalCode("560001")
                .country("India")
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(2)
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>())
                .totalPrice(new BigDecimal("250000.00"))
                .build();

        CartItem cartItem = CartItem.builder()
                .id(1L)
                .cart(cart)
                .product(product)
                .quantity(5)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("250000.00"))
                .build();

        cart.getCartItems().add(cartItem);

        OrderCheckoutRequestDto request = new OrderCheckoutRequestDto();
        request.setAddressId(20L);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(addressRepository.findByIdAndUserId(20L, 1L))
                .thenReturn(Optional.of(address));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(productRepository.findByIdWithLock(101L))
                .thenReturn(Optional.of(product));

        // 2. ACT & ASSERT: Verify ResourceNotFoundException with INSUFFICIENT_STOCK and unchanged stock
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> orderService.checkout(userEmail, request)
        );

        assertEquals(ErrorCode.INSUFFICIENT_STOCK, exception.getErrorCode());
        assertEquals("Insufficient stock for product: Laptop. Available: 2", exception.getMessage());
        assertEquals(2, product.getStockQuantity());

        verify(productRepository).findByIdWithLock(101L);
        verify(productRepository, never()).save(any());
        verify(cartRepository, never()).save(any());
        verifyNoInteractions(orderRepository);
    }

    @Test
    void checkout_shouldPersistUpdatedStockSavedOrderAndClearedCartInOrder() {

        // 1. ARRANGE
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Address address = Address.builder()
                .id(20L)
                .user(user)
                .fullName("John Doe")
                .phoneNumber("9876543210")
                .streetAddress("123 Main Street")
                .city("Bengaluru")
                .state("Karnataka")
                .postalCode("560001")
                .country("India")
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Mechanical Keyboard")
                .price(new BigDecimal("4000.00"))
                .stockQuantity(10)
                .build();

        Cart cart = Cart.builder()
                .id(10L)
                .user(user)
                .cartItems(new ArrayList<>())
                .totalPrice(new BigDecimal("12000.00"))
                .build();

        CartItem cartItem = CartItem.builder()
                .id(1L)
                .cart(cart)
                .product(product)
                .quantity(3)
                .unitPrice(new BigDecimal("4000.00"))
                .subTotal(new BigDecimal("12000.00"))
                .build();

        cart.getCartItems().add(cartItem);

        OrderCheckoutRequestDto request = new OrderCheckoutRequestDto();
        request.setAddressId(20L);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(addressRepository.findByIdAndUserId(20L, 1L))
                .thenReturn(Optional.of(address));

        when(cartRepository.findByUserId(1L))
                .thenReturn(Optional.of(cart));

        when(productRepository.findByIdWithLock(101L))
                .thenReturn(Optional.of(product));

        when(orderRepository.save(any(Order.class)))
                .thenAnswer(invocation -> {
                    Order orderToSave = invocation.getArgument(0);
                    orderToSave.setId(505L);
                    return orderToSave;
                });

        // 2. ACT
        orderService.checkout(userEmail, request);


        // 3. ASSERT: Capture exact entities passed to save() and verify execution sequence
        ArgumentCaptor<Product> productCaptor = ArgumentCaptor.forClass(Product.class);
        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        ArgumentCaptor<Cart> cartCaptor = ArgumentCaptor.forClass(Cart.class);

        InOrder inOrder = inOrder(productRepository, orderRepository, cartRepository);
        inOrder.verify(productRepository).save(productCaptor.capture());
        inOrder.verify(orderRepository).save(orderCaptor.capture());
        inOrder.verify(cartRepository).save(cartCaptor.capture());

        // Inspect captured Product
        Product savedProduct = productCaptor.getValue();
        assertEquals(101L, savedProduct.getId());
        assertEquals(7, savedProduct.getStockQuantity());

        // Inspect captured Order entity (including parent-child link on OrderItem)
        Order savedOrder = orderCaptor.getValue();
        assertEquals(user, savedOrder.getUser());
        assertEquals(OrderStatus.PENDING, savedOrder.getOrderStatus());
        assertEquals(0, new BigDecimal("12000.00").compareTo(savedOrder.getTotalAmount()));
        assertEquals(1, savedOrder.getOrderItems().size());
        assertSame(savedOrder, savedOrder.getOrderItems().get(0).getOrder());
        assertEquals(3, savedOrder.getOrderItems().get(0).getQuantity());

        // Inspect captured Cart
        Cart savedCart = cartCaptor.getValue();
        assertTrue(savedCart.getCartItems().isEmpty());
        assertEquals(0, BigDecimal.ZERO.compareTo(savedCart.getTotalPrice()));
    }

    @Test
    void getUserOrders_shouldReturnPagedOrderDtosSuccessfully() {

        // 1. ARRANGE
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .build();

        Order order1 = Order.builder()
                .id(501L)
                .user(user)
                .totalAmount(new BigDecimal("50000.00"))
                .orderStatus(OrderStatus.CONFIRMED)
                .shippingAddress("123 Main Street, Bengaluru")
                .orderItems(new ArrayList<>())
                .build();

        OrderItem item1 = OrderItem.builder()
                .id(1L)
                .order(order1)
                .product(product)
                .quantity(1)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("50000.00"))
                .build();
        order1.getOrderItems().add(item1);

        Order order2 = Order.builder()
                .id(502L)
                .user(user)
                .totalAmount(new BigDecimal("100000.00"))
                .orderStatus(OrderStatus.DELIVERED)
                .shippingAddress("123 Main Street, Bengaluru")
                .orderItems(new ArrayList<>())
                .build();

        Pageable pageable = PageRequest.of(0, 2);
        // Simulate 2 items on page 0 out of 3 total orders (so totalPages = 2, first = true, last = false)
        Page<Order> orderPage = new PageImpl<>(List.of(order1, order2), pageable, 3);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(orderRepository.findByUserId(1L, pageable))
                .thenReturn(orderPage);

        // 2. ACT
        PageResponse<OrderResponseDto> response = orderService.getUserOrders(userEmail, pageable);

        // 3. ASSERT: Verify PageResponse metadata and mapped OrderResponseDto content
        assertNotNull(response);
        assertEquals(2, response.getContent().size());
        assertEquals(0, response.getPageNumber());
        assertEquals(2, response.getPageSize());
        assertEquals(3L, response.getTotalElements());
        assertEquals(2, response.getTotalPages());
        assertTrue(response.isFirst());
        assertFalse(response.isLast());

        OrderResponseDto firstDto = response.getContent().get(0);
        assertEquals(501L, firstDto.getId());
        assertEquals(1L, firstDto.getUserId());
        assertEquals(userEmail, firstDto.getUserEmail());
        assertEquals(OrderStatus.CONFIRMED, firstDto.getOrderStatus());
        assertEquals(0, new BigDecimal("50000.00").compareTo(firstDto.getTotalAmount()));
        assertEquals(1, firstDto.getOrderItems().size());

        OrderResponseDto secondDto = response.getContent().get(1);
        assertEquals(502L, secondDto.getId());
        assertEquals(OrderStatus.DELIVERED, secondDto.getOrderStatus());
        assertTrue(secondDto.getOrderItems().isEmpty());

        verify(userRepository).findByEmail(userEmail);
        verify(orderRepository).findByUserId(1L, pageable);
    }

    @Test
    void getUserOrders_whenUserDoesNotExist_shouldThrowResourceNotFoundException() {
        // 1. ARRANGE
        String userEmail = "missing@example.com";
        Pageable pageable = PageRequest.of(0, 10);

        // Stub
        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> orderService.getUserOrders(userEmail, pageable)
        );

        assertEquals(ErrorCode.UNAUTHORIZED_ACCESS, exception.getErrorCode());
        assertEquals("User not found", exception.getMessage());


        verify(userRepository).findByEmail(userEmail);
        verifyNoInteractions(orderRepository);
    }

    @Test
    void getOrderById_whenOrderBelongsToUser_shouldReturnOrderResponseDto() {

        // 1. ARRANGE
        String userEmail = "john@example.com";

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .build();

        Order order = Order.builder()
                .id(501L)
                .user(user)
                .totalAmount(new BigDecimal("100000.00"))
                .orderStatus(OrderStatus.PROCESSING)
                .shippingAddress("John Doe, 123 Main Street, Bengaluru, Karnataka - 560001, India | Phone: 9876543210")
                .orderItems(new ArrayList<>())
                .build();

        OrderItem orderItem = OrderItem.builder()
                .id(10L)
                .order(order)
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        order.getOrderItems().add(orderItem);

        // Stubbing
        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(orderRepository.findByIdAndUserId(501L, 1L))
                .thenReturn(Optional.of(order));

        // 2. ACT
        OrderResponseDto response = orderService.getOrderById(userEmail, 501L);

        // 3. ASSERT
        assertNotNull(response);
        assertEquals(501L, response.getId());
        assertEquals(1L, response.getUserId());
        assertEquals(userEmail, response.getUserEmail());
        assertEquals(OrderStatus.PROCESSING, response.getOrderStatus());
        assertEquals(0, new BigDecimal("100000.00").compareTo(response.getTotalAmount()));
        assertEquals(
                "John Doe, 123 Main Street, Bengaluru, Karnataka - 560001, India | Phone: 9876543210",
                response.getShippingAddress()
        );

        assertEquals(1, response.getOrderItems().size());
        OrderItemResponseDto itemDto = response.getOrderItems().get(0);
        assertEquals(10L, itemDto.getId());
        assertEquals(101L, itemDto.getProductId());
        assertEquals("Laptop", itemDto.getProductName());
        assertEquals(2, itemDto.getQuantity());
        assertEquals(0, new BigDecimal("50000.00").compareTo(itemDto.getUnitPrice()));
        assertEquals(0, new BigDecimal("100000.00").compareTo(itemDto.getSubTotal()));

        verify(userRepository).findByEmail(userEmail);
        verify(orderRepository).findByIdAndUserId(501L, 1L);
    }

    @Test
    void getOrderById_whenUserDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE
        String userEmail = "missing@example.com";
        Long orderId = 501L;

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> orderService.getOrderById(userEmail, orderId)
        );

        assertEquals(ErrorCode.UNAUTHORIZED_ACCESS, exception.getErrorCode());
        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findByEmail(userEmail);
        verifyNoInteractions(orderRepository);
    }

    @Test
    void getOrderById_whenOrderDoesNotExistOrBelongsToAnotherUser_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE: User exists (id = 1L), but order 999L is not found for this user
        String userEmail = "john@example.com";
        Long orderId = 999L;

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(orderRepository.findByIdAndUserId(orderId, 1L))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> orderService.getOrderById(userEmail, orderId)
        );

        assertEquals(ErrorCode.INVALID_INPUT, exception.getErrorCode());
        assertEquals("Order not found with ID: 999", exception.getMessage());

        verify(userRepository).findByEmail(userEmail);
        verify(orderRepository).findByIdAndUserId(orderId, 1L);
    }

    @Test
    void getAllOrders_shouldReturnPaginatedOrdersAcrossAllUsers() {

        // 1. ARRANGE: Two orders belonging to two different users
        User user1 = User.builder()
                .id(1L)
                .email("john@example.com")
                .build();

        User user2 = User.builder()
                .id(2L)
                .email("jane@example.com")
                .build();

        Order order1 = Order.builder()
                .id(501L)
                .user(user1)
                .totalAmount(new BigDecimal("25000.00"))
                .orderStatus(OrderStatus.PENDING)
                .shippingAddress("123 Main Street, Bengaluru")
                .orderItems(new ArrayList<>())
                .build();

        Order order2 = Order.builder()
                .id(502L)
                .user(user2)
                .totalAmount(new BigDecimal("75000.00"))
                .orderStatus(OrderStatus.SHIPPED)
                .shippingAddress("456 Park Avenue, Mumbai")
                .orderItems(new ArrayList<>())
                .build();

        Pageable pageable = PageRequest.of(0, 10);
        Page<Order> orderPage = new PageImpl<>(List.of(order1, order2), pageable, 2);

        when(orderRepository.findAll(pageable))
                .thenReturn(orderPage);

        // 2. ACT
        PageResponse<OrderResponseDto> response = orderService.getAllOrders(pageable);

        // 3. ASSERT
        assertNotNull(response);
        assertEquals(2, response.getContent().size());
        assertEquals(0, response.getPageNumber());
        assertEquals(10, response.getPageSize());
        assertEquals(2L, response.getTotalElements());
        assertEquals(1, response.getTotalPages());
        assertTrue(response.isFirst());
        assertTrue(response.isLast());

        OrderResponseDto firstDto = response.getContent().get(0);
        assertEquals(501L, firstDto.getId());
        assertEquals(1L, firstDto.getUserId());
        assertEquals("john@example.com", firstDto.getUserEmail());
        assertEquals(OrderStatus.PENDING, firstDto.getOrderStatus());

        OrderResponseDto secondDto = response.getContent().get(1);
        assertEquals(502L, secondDto.getId());
        assertEquals(2L, secondDto.getUserId());
        assertEquals("jane@example.com", secondDto.getUserEmail());
        assertEquals(OrderStatus.SHIPPED, secondDto.getOrderStatus());

        verify(orderRepository).findAll(pageable);
        verifyNoInteractions(userRepository);
    }

    @Test
    void getAllOrders_whenNoOrdersExist_shouldReturnEmptyPageResponse() {

        // 1. ARRANGE: Stub orderRepository.findAll(pageable) to return an empty Page
        Pageable pageable = PageRequest.of(0, 10);
        Page<Order> emptyPage = new PageImpl<>(List.of(), pageable, 0);

        when(orderRepository.findAll(pageable))
                .thenReturn(emptyPage);

        // 2. ACT
        PageResponse<OrderResponseDto> response = orderService.getAllOrders(pageable);

        // 3. ASSERT
        assertNotNull(response);
        assertTrue(response.getContent().isEmpty());
        assertEquals(0, response.getPageNumber());
        assertEquals(10, response.getPageSize());
        assertEquals(0L, response.getTotalElements());
        assertEquals(0, response.getTotalPages());
        assertTrue(response.isFirst());
        assertTrue(response.isLast());

        verify(orderRepository).findAll(pageable);
        verifyNoInteractions(userRepository);
    }

    @Test
    void updateOrderStatus_withValidTransition_shouldUpdateStatusAndSaveOrder() {

        // 1. ARRANGE: Order is currently PENDING, admin updates it to CONFIRMED
        Long orderId = 501L;

        User user = User.builder()
                .id(1L)
                .email("john@example.com")
                .build();

        Order order = Order.builder()
                .id(orderId)
                .user(user)
                .totalAmount(new BigDecimal("50000.00"))
                .orderStatus(OrderStatus.PENDING)
                .shippingAddress("123 Main Street, Bengaluru")
                .orderItems(new ArrayList<>())
                .build();

        OrderStatusUpdateDto request = new OrderStatusUpdateDto();
        request.setStatus(OrderStatus.CONFIRMED);

        when(orderRepository.findById(orderId))
                .thenReturn(Optional.of(order));

        when(orderRepository.save(order))
                .thenReturn(order);

        // 2. ACT
        OrderResponseDto response = orderService.updateOrderStatus(orderId, request);

        // 3. ASSERT
        assertNotNull(response);
        assertEquals(orderId, response.getId());
        assertEquals(OrderStatus.CONFIRMED, response.getOrderStatus());
        assertEquals(OrderStatus.CONFIRMED, order.getOrderStatus());

        verify(orderRepository).findById(orderId);
        verify(orderRepository).save(order);
        verifyNoInteractions(productRepository);
    }

    @Test
    void updateOrderStatus_whenOrderDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE
        Long orderId = 999L;
        OrderStatusUpdateDto request = new OrderStatusUpdateDto();
        request.setStatus(OrderStatus.CONFIRMED);

        when(orderRepository.findById(orderId))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> orderService.updateOrderStatus(orderId, request)
        );

        assertEquals(ErrorCode.INVALID_INPUT, exception.getErrorCode());
        assertEquals("Order not found with ID: 999", exception.getMessage());

        verify(orderRepository).findById(orderId);
        verify(orderRepository, never()).save(any());
        verifyNoInteractions(productRepository);
    }

    @Test
    void updateOrderStatus_withInvalidTransition_shouldThrowBadRequestException() {

        // 1. ARRANGE: Order is PENDING, and admin attempts to jump directly to DELIVERED
        Long orderId = 501L;

        Order order = Order.builder()
                .id(orderId)
                .orderStatus(OrderStatus.PENDING)
                .orderItems(new ArrayList<>())
                .build();

        OrderStatusUpdateDto request = new OrderStatusUpdateDto();
        request.setStatus(OrderStatus.DELIVERED);

        when(orderRepository.findById(orderId))
                .thenReturn(Optional.of(order));

        // 2. ACT & ASSERT
        BadRequestException exception = assertThrows(
                BadRequestException.class,
                () -> orderService.updateOrderStatus(orderId, request)
        );

        assertEquals(ErrorCode.INVALID_INPUT, exception.getErrorCode());
        assertEquals("Invalid status transition from PENDING to DELIVERED", exception.getMessage());
        assertEquals(OrderStatus.PENDING, order.getOrderStatus());

        verify(orderRepository).findById(orderId);
        verify(orderRepository, never()).save(any());
        verifyNoInteractions(productRepository);
    }

    @Test
    void updateOrderStatus_whenAdminCancelsOrder_shouldRestoreInventoryAndSaveCancelledOrder() {

        // 1. ARRANGE: Order is CONFIRMED with 2 units of Laptop; current product stock is 8
        Long orderId = 501L;

        User user = User.builder()
                .id(1L)
                .email("john@example.com")
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(8)
                .build();

        Order order = Order.builder()
                .id(orderId)
                .user(user)
                .totalAmount(new BigDecimal("100000.00"))
                .orderStatus(OrderStatus.CONFIRMED)
                .shippingAddress("123 Main Street, Bengaluru")
                .orderItems(new ArrayList<>())
                .build();

        OrderItem orderItem = OrderItem.builder()
                .id(1L)
                .order(order)
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        order.getOrderItems().add(orderItem);

        OrderStatusUpdateDto request = new OrderStatusUpdateDto();
        request.setStatus(OrderStatus.CANCELLED);

        when(orderRepository.findById(orderId))
                .thenReturn(Optional.of(order));

        when(productRepository.findByIdWithLock(101L))
                .thenReturn(Optional.of(product));

        when(orderRepository.save(order))
                .thenReturn(order);

        // 2. ACT
        OrderResponseDto response = orderService.updateOrderStatus(orderId, request);

        // 3. ASSERT: Verify order status is CANCELLED and product stock was restored (8 + 2 = 10)
        assertNotNull(response);
        assertEquals(orderId, response.getId());
        assertEquals(OrderStatus.CANCELLED, response.getOrderStatus());
        assertEquals(OrderStatus.CANCELLED, order.getOrderStatus());
        assertEquals(10, product.getStockQuantity());

        verify(orderRepository).findById(orderId);
        verify(productRepository).findByIdWithLock(101L);
        verify(productRepository).save(product);
        verify(orderRepository).save(order);
    }

    @Test
    void updateOrderStatus_whenProductDoesNotExistDuringInventoryRestoration_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE: Order is PROCESSING, admin attempts to CANCEL, but product 101L no longer exists
        Long orderId = 501L;

        Product missingProduct = Product.builder()
                .id(101L)
                .name("Discontinued Laptop")
                .build();

        Order order = Order.builder()
                .id(orderId)
                .orderStatus(OrderStatus.PROCESSING)
                .orderItems(new ArrayList<>())
                .build();

        OrderItem orderItem = OrderItem.builder()
                .id(1L)
                .order(order)
                .product(missingProduct)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        order.getOrderItems().add(orderItem);

        OrderStatusUpdateDto request = new OrderStatusUpdateDto();
        request.setStatus(OrderStatus.CANCELLED);

        when(orderRepository.findById(orderId))
                .thenReturn(Optional.of(order));

        when(productRepository.findByIdWithLock(101L))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> orderService.updateOrderStatus(orderId, request)
        );

        assertEquals(ErrorCode.PRODUCT_NOT_FOUND, exception.getErrorCode());
        assertEquals("Product not found with ID: 101", exception.getMessage());
        assertEquals(OrderStatus.PROCESSING, order.getOrderStatus());

        verify(orderRepository).findById(orderId);
        verify(productRepository).findByIdWithLock(101L);
        verify(productRepository, never()).save(any());
        verify(orderRepository, never()).save(any());
    }

    @Test
    void updateOrderStatus_fromProcessingToShipped_shouldUpdateStatusAndSaveOrder() {

        // 1. ARRANGE: Order is currently PROCESSING, admin updates it to SHIPPED
        Long orderId = 501L;

        User user = User.builder()
                .id(1L)
                .email("john@example.com")
                .build();

        Order order = Order.builder()
                .id(orderId)
                .user(user)
                .totalAmount(new BigDecimal("50000.00"))
                .orderStatus(OrderStatus.PROCESSING)
                .shippingAddress("123 Main Street, Bengaluru")
                .orderItems(new ArrayList<>())
                .build();

        OrderStatusUpdateDto request = new OrderStatusUpdateDto();
        request.setStatus(OrderStatus.SHIPPED);

        when(orderRepository.findById(orderId))
                .thenReturn(Optional.of(order));

        when(orderRepository.save(order))
                .thenReturn(order);

        // 2. ACT
        OrderResponseDto response = orderService.updateOrderStatus(orderId, request);

        // 3. ASSERT
        assertNotNull(response);
        assertEquals(orderId, response.getId());
        assertEquals(OrderStatus.SHIPPED, response.getOrderStatus());
        assertEquals(OrderStatus.SHIPPED, order.getOrderStatus());

        verify(orderRepository).findById(orderId);
        verify(orderRepository).save(order);
        verifyNoInteractions(productRepository);
    }

    @Test
    void updateOrderStatus_fromShippedToDelivered_shouldUpdateStatusAndSaveOrder() {

        // 1. ARRANGE: Order is currently SHIPPED, admin updates it to DELIVERED
        Long orderId = 501L;

        User user = User.builder()
                .id(1L)
                .email("john@example.com")
                .build();

        Order order = Order.builder()
                .id(orderId)
                .user(user)
                .totalAmount(new BigDecimal("50000.00"))
                .orderStatus(OrderStatus.SHIPPED)
                .shippingAddress("123 Main Street, Bengaluru")
                .orderItems(new ArrayList<>())
                .build();

        OrderStatusUpdateDto request = new OrderStatusUpdateDto();
        request.setStatus(OrderStatus.DELIVERED);

        when(orderRepository.findById(orderId))
                .thenReturn(Optional.of(order));

        when(orderRepository.save(order))
                .thenReturn(order);

        // 2. ACT
        OrderResponseDto response = orderService.updateOrderStatus(orderId, request);

        // 3. ASSERT
        assertNotNull(response);
        assertEquals(orderId, response.getId());
        assertEquals(OrderStatus.DELIVERED, response.getOrderStatus());
        assertEquals(OrderStatus.DELIVERED, order.getOrderStatus());

        verify(orderRepository).findById(orderId);
        verify(orderRepository).save(order);
        verifyNoInteractions(productRepository);
    }

    @Test
    void cancelOrder_whenOrderIsCancellable_shouldCancelOrderAndRestoreInventory() {

        // 1. ARRANGE: Order is PENDING with 3 units of Laptop; current product stock is 7
        String userEmail = "john@example.com";
        Long orderId = 501L;

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product product = Product.builder()
                .id(101L)
                .name("Laptop")
                .price(new BigDecimal("50000.00"))
                .stockQuantity(7)
                .build();

        Order order = Order.builder()
                .id(orderId)
                .user(user)
                .totalAmount(new BigDecimal("150000.00"))
                .orderStatus(OrderStatus.PENDING)
                .shippingAddress("123 Main Street, Bengaluru")
                .orderItems(new ArrayList<>())
                .build();

        OrderItem orderItem = OrderItem.builder()
                .id(1L)
                .order(order)
                .product(product)
                .quantity(3)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("150000.00"))
                .build();

        order.getOrderItems().add(orderItem);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(orderRepository.findByIdAndUserId(orderId, 1L))
                .thenReturn(Optional.of(order));

        when(productRepository.findByIdWithLock(101L))
                .thenReturn(Optional.of(product));

        when(orderRepository.save(order))
                .thenReturn(order);

        // 2. ACT
        OrderResponseDto response = orderService.cancelOrder(userEmail, orderId);

        // 3. ASSERT: Verify status became CANCELLED and stock increased from 7 to 10
        assertNotNull(response);
        assertEquals(orderId, response.getId());
        assertEquals(OrderStatus.CANCELLED, response.getOrderStatus());
        assertEquals(OrderStatus.CANCELLED, order.getOrderStatus());
        assertEquals(10, product.getStockQuantity());

        verify(userRepository).findByEmail(userEmail);
        verify(orderRepository).findByIdAndUserId(orderId, 1L);
        verify(productRepository).findByIdWithLock(101L);
        verify(productRepository).save(product);
        verify(orderRepository).save(order);
    }

    @Test
    void cancelOrder_whenUserDoesNotExist_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE
        String userEmail = "missing@example.com";
        Long orderId = 501L;

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> orderService.cancelOrder(userEmail, orderId)
        );

        assertEquals(ErrorCode.UNAUTHORIZED_ACCESS, exception.getErrorCode());
        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findByEmail(userEmail);
        verifyNoInteractions(orderRepository, productRepository);
    }

    @Test
    void cancelOrder_whenOrderDoesNotExistOrBelongsToAnotherUser_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE: User exists (id = 1L), but order 999L is not found for this user
        String userEmail = "john@example.com";
        Long orderId = 999L;

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(orderRepository.findByIdAndUserId(orderId, 1L))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> orderService.cancelOrder(userEmail, orderId)
        );

        assertEquals(ErrorCode.INVALID_INPUT, exception.getErrorCode());
        assertEquals("Order not found with ID: 999", exception.getMessage());

        verify(userRepository).findByEmail(userEmail);
        verify(orderRepository).findByIdAndUserId(orderId, 1L);
        verify(orderRepository, never()).save(any());
        verifyNoInteractions(productRepository);
    }

    @Test
    void cancelOrder_whenOrderIsAlreadyShipped_shouldThrowBadRequestException() {

        // 1. ARRANGE: Order exists for user, but its status is already SHIPPED
        String userEmail = "john@example.com";
        Long orderId = 501L;

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Order order = Order.builder()
                .id(orderId)
                .user(user)
                .orderStatus(OrderStatus.SHIPPED)
                .orderItems(new ArrayList<>())
                .build();

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(orderRepository.findByIdAndUserId(orderId, 1L))
                .thenReturn(Optional.of(order));

        // 2. ACT & ASSERT
        BadRequestException exception = assertThrows(
                BadRequestException.class,
                () -> orderService.cancelOrder(userEmail, orderId)
        );

        assertEquals(ErrorCode.INVALID_INPUT, exception.getErrorCode());
        assertEquals("Order cannot be cancelled in its current state: SHIPPED", exception.getMessage());
        assertEquals(OrderStatus.SHIPPED, order.getOrderStatus());

        verify(userRepository).findByEmail(userEmail);
        verify(orderRepository).findByIdAndUserId(orderId, 1L);
        verify(orderRepository, never()).save(any());
        verifyNoInteractions(productRepository);
    }

    @Test
    void cancelOrder_whenProductDoesNotExistDuringInventoryRestoration_shouldThrowResourceNotFoundException() {

        // 1. ARRANGE: Order is CONFIRMED for the user, but product 101L no longer exists in DB
        String userEmail = "john@example.com";
        Long orderId = 501L;

        User user = User.builder()
                .id(1L)
                .email(userEmail)
                .build();

        Product missingProduct = Product.builder()
                .id(101L)
                .name("Discontinued Laptop")
                .build();

        Order order = Order.builder()
                .id(orderId)
                .user(user)
                .orderStatus(OrderStatus.CONFIRMED)
                .orderItems(new ArrayList<>())
                .build();

        OrderItem orderItem = OrderItem.builder()
                .id(1L)
                .order(order)
                .product(missingProduct)
                .quantity(2)
                .unitPrice(new BigDecimal("50000.00"))
                .subTotal(new BigDecimal("100000.00"))
                .build();

        order.getOrderItems().add(orderItem);

        when(userRepository.findByEmail(userEmail))
                .thenReturn(Optional.of(user));

        when(orderRepository.findByIdAndUserId(orderId, 1L))
                .thenReturn(Optional.of(order));

        when(productRepository.findByIdWithLock(101L))
                .thenReturn(Optional.empty());

        // 2. ACT & ASSERT
        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> orderService.cancelOrder(userEmail, orderId)
        );

        assertEquals(ErrorCode.PRODUCT_NOT_FOUND, exception.getErrorCode());
        assertEquals("Product not found with ID: 101", exception.getMessage());

        verify(userRepository).findByEmail(userEmail);
        verify(orderRepository).findByIdAndUserId(orderId, 1L);
        verify(productRepository).findByIdWithLock(101L);
        verify(productRepository, never()).save(any());
        verify(orderRepository, never()).save(any());
    }

}

















