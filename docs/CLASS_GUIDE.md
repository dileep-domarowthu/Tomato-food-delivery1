# Phases and class guide

The phases are the order to study and verify the code in. Full code is in the named files; base package `com.tomato.food_delivery`.

## Phase 1: foundation, errors

### `com.tomato.food_delivery.TomatoApplication` (TomatoApplication.java)
Starts the app (main). Annotations: @SpringBootApplication (auto-config and scanning), @EnableScheduling (background jobs). Works with: Everything.

### `com.tomato.food_delivery.config.AppProperties` (AppProperties.java)
Typed settings from application.yml. Annotations: @ConfigurationProperties binds app.*. Works with: Most services.

### `com.tomato.food_delivery.config.AppConfig` (AppConfig.java)
Beans: passwordEncoder, trackingListener (Redis pub/sub), openApi. Annotations: @Configuration, @Bean, @EnableConfigurationProperties. Works with: TrackingService.

### `com.tomato.food_delivery.exception.ApiException` (ApiException.java)
Business error with HTTP status and code; factory methods notFound, forbidden, conflict, bad. Annotations: None. Works with: GlobalExceptionHandler.

### `com.tomato.food_delivery.exception.ApiError` (ApiError.java)
The single error JSON shape. Annotations: None (record). Works with: Handler, security filters.

### `com.tomato.food_delivery.exception.GlobalExceptionHandler` (GlobalExceptionHandler.java)
Turns exceptions into ApiError: api, invalid, unreadable, race, other. Annotations: @RestControllerAdvice, @ExceptionHandler. Works with: All controllers.

## Phase 2: data model

### `com.tomato.food_delivery.enums.Role` (Role.java)
Four user roles. Annotations: None. Works with: Security.

### `com.tomato.food_delivery.enums.OrderStatus` (OrderStatus.java)
canTransitionTo holds the state machine; isTerminal. Annotations: None. Works with: OrderService.

### `com.tomato.food_delivery.enums.OfferStatus` (OfferStatus.java)
Offer life cycle. Annotations: None. Works with: Dispatch.

### `com.tomato.food_delivery.enums.DelayReason` (DelayReason.java)
Delay categories. Annotations: None. Works with: Support.

### `com.tomato.food_delivery.entity.CustomerOrder` (CustomerOrder.java)
The order; touch() updates updatedAt. Named to avoid the SQL word Order. Annotations: @Entity, @PreUpdate, @Enumerated(STRING). Works with: Most services.

### `com.tomato.food_delivery.entity.CustomerProfile` (CustomerProfile.java)
Customer row. Annotations: @Entity. Works with: AccountService.

### `com.tomato.food_delivery.entity.MenuItem` (MenuItem.java)
Server-side prices. Annotations: @Entity. Works with: OrderService.

### `com.tomato.food_delivery.entity.OrderItem` (OrderItem.java)
Order line with the price paid. Annotations: @GeneratedValue (database id). Works with: OrderService.

### `com.tomato.food_delivery.entity.OrderStatusHistory` (OrderStatusHistory.java)
Audit trail. Annotations: @Entity. Works with: OrderService, SupportTools.

### `com.tomato.food_delivery.entity.OutboxEvent` (OutboxEvent.java)
Pending dispatch event. Annotations: @Entity. Works with: OrderService, DispatchQueue.

### `com.tomato.food_delivery.entity.Payment` (Payment.java)
Successful payment. Annotations: @Entity. Works with: PaymentService.

### `com.tomato.food_delivery.entity.RestaurantProfile` (RestaurantProfile.java)
Restaurant coordinates. Annotations: @Entity. Works with: OrderService.

### `com.tomato.food_delivery.entity.RiderAssignment` (RiderAssignment.java)
Confirmed assignment. Annotations: @Entity. Works with: RiderOfferService.

### `com.tomato.food_delivery.entity.RiderOffer` (RiderOffer.java)
30-second offer. Annotations: @Entity. Works with: Dispatch.

### `com.tomato.food_delivery.entity.RiderProfile` (RiderProfile.java)
capacity and activeOrders. Annotations: @Entity. Works with: Dispatch.

### `com.tomato.food_delivery.entity.User` (User.java)
Login account. Annotations: @Entity/@Table map to a table, @Id is the key. Works with: UserRepository.

### `com.tomato.food_delivery.repository.CustomerProfileRepository` (CustomerProfileRepository.java)
CRUD for CustomerProfile Annotations: JpaRepository generates the queries. Works with: Services.

### `com.tomato.food_delivery.repository.IdempotencyRepository` (IdempotencyRepository.java)
claim, find, link using ON CONFLICT. Annotations: @Repository. Works with: OrderService.

### `com.tomato.food_delivery.repository.MenuItemRepository` (MenuItemRepository.java)
CRUD for MenuItem Annotations: JpaRepository generates the queries. Works with: Services.

### `com.tomato.food_delivery.repository.OrderItemRepository` (OrderItemRepository.java)
CRUD for OrderItem Annotations: JpaRepository generates the queries. Works with: Services.

### `com.tomato.food_delivery.repository.OrderRepository` (OrderRepository.java)
lock (row lock), listing queries, lockWaiting. Annotations: @Lock(PESSIMISTIC_WRITE), SKIP LOCKED. Works with: Orders, dispatch.

### `com.tomato.food_delivery.repository.OrderStatusHistoryRepository` (OrderStatusHistoryRepository.java)
CRUD for OrderStatusHistory Annotations: JpaRepository generates the queries. Works with: Services.

### `com.tomato.food_delivery.repository.OutboxRepository` (OutboxRepository.java)
lockBatch for the relay. Annotations: native SKIP LOCKED. Works with: DispatchQueue.

### `com.tomato.food_delivery.repository.PaymentRepository` (PaymentRepository.java)
CRUD for Payment Annotations: JpaRepository generates the queries. Works with: Services.

### `com.tomato.food_delivery.repository.RestaurantProfileRepository` (RestaurantProfileRepository.java)
CRUD for RestaurantProfile Annotations: JpaRepository generates the queries. Works with: Services.

### `com.tomato.food_delivery.repository.RiderAssignmentRepository` (RiderAssignmentRepository.java)
CRUD for RiderAssignment Annotations: JpaRepository generates the queries. Works with: Services.

### `com.tomato.food_delivery.repository.RiderOfferRepository` (RiderOfferRepository.java)
findOpen, lock, expire, cancelPending. Annotations: @Modifying bulk update. Works with: Dispatch.

### `com.tomato.food_delivery.repository.RiderProfileRepository` (RiderProfileRepository.java)
lock waits; lockIfFree skips a locked rider. Annotations: @Lock, native query. Works with: Dispatch.

### `com.tomato.food_delivery.repository.UserRepository` (UserRepository.java)
findByEmail, countByRole, nextId. Annotations: @Query native sequence. Works with: Auth, IdGenerator.

### `com.tomato.food_delivery.repository.WebhookEventRepository` (WebhookEventRepository.java)
claim returns false for a replay. Annotations: @Repository. Works with: PaymentService.

## Phase 3: authentication

### `com.tomato.food_delivery.security.CurrentUser` (CurrentUser.java)
Authenticated id and role. Annotations: None. Works with: Controllers.

### `com.tomato.food_delivery.security.JwtService` (JwtService.java)
issue and parse 24 h tokens. Annotations: @Service. Works with: Auth, filter.

### `com.tomato.food_delivery.security.JwtAuthFilter` (JwtAuthFilter.java)
Reads the Bearer token and sets the security context. Annotations: extends OncePerRequestFilter. Works with: JwtService.

### `com.tomato.food_delivery.security.SecurityConfig` (SecurityConfig.java)
chain: public paths, stateless, 401/403 JSON. Annotations: @Configuration, @Bean. Works with: Filters.

### `com.tomato.food_delivery.service.IdGenerator` (IdGenerator.java)
next(prefix) makes ORD101-style ids. Annotations: @Component. Works with: UserRepository.

### `com.tomato.food_delivery.service.AccountService` (AccountService.java)
create user plus profile. Annotations: @Transactional (all or nothing). Works with: Auth, eval.

### `com.tomato.food_delivery.service.AuthService` (AuthService.java)
register, login, seedAdmin. Annotations: @EventListener runs after startup. Works with: AccountService, JwtService.

### `com.tomato.food_delivery.controller.AuthController` (AuthController.java)
HTTP endpoints for Auth; thin, delegates. Annotations: @RestController, @RequestMapping and @Get/@PostMapping map URLs; @Valid validates; @AuthenticationPrincipal gives the user. Works with: Services.

## Phase 4: orders

### `com.tomato.food_delivery.dto.Requests` (Requests.java)
Input DTOs. Annotations: Bean Validation (@NotBlank, @Min), @JsonAlias. Works with: Controllers.

### `com.tomato.food_delivery.dto.Responses` (Responses.java)
Output DTOs. Annotations: @JsonInclude omits nulls. Works with: Controllers.

### `com.tomato.food_delivery.service.OrderService` (OrderService.java)
create, changeStatus, findVisible, mine, view. Annotations: @Transactional. Works with: Repositories, outbox, events.

### `com.tomato.food_delivery.service.OrderChanged` (OrderChanged.java)
In-process event. Annotations: None. Works with: TrackingService.

### `com.tomato.food_delivery.controller.OrderController` (OrderController.java)
HTTP endpoints for Order; thin, delegates. Annotations: @RestController, @RequestMapping and @Get/@PostMapping map URLs; @Valid validates; @AuthenticationPrincipal gives the user. Works with: Services.

### `com.tomato.food_delivery.controller.RestaurantController` (RestaurantController.java)
HTTP endpoints for Restaurant; thin, delegates. Annotations: @RestController, @RequestMapping and @Get/@PostMapping map URLs; @Valid validates; @AuthenticationPrincipal gives the user. Works with: Services.

## Phase 5: payment

### `com.tomato.food_delivery.util.Hmac` (Hmac.java)
sign and verify (constant time). Annotations: None. Works with: PaymentService.

### `com.tomato.food_delivery.payment.PaymentService` (PaymentService.java)
handle: verify, dedupe, check amount, mark PLACED. Annotations: @Transactional. Works with: OrderService.

### `com.tomato.food_delivery.controller.PaymentController` (PaymentController.java)
HTTP endpoints for Payment; thin, delegates. Annotations: @RestController, @RequestMapping and @Get/@PostMapping map URLs; @Valid validates; @AuthenticationPrincipal gives the user. Works with: Services.

## Phase 6: rider location

### `com.tomato.food_delivery.service.RiderLocationService` (RiderLocationService.java)
update, isOnline, position, nearest, removeSilentRiders. Annotations: @Scheduled. Works with: Redis.

### `com.tomato.food_delivery.controller.RiderController` (RiderController.java)
HTTP endpoints for Rider; thin, delegates. Annotations: @RestController, @RequestMapping and @Get/@PostMapping map URLs; @Valid validates; @AuthenticationPrincipal gives the user. Works with: Services.

## Phase 7: dispatch

### `com.tomato.food_delivery.dispatch.DispatchQueue` (DispatchQueue.java)
relayOutbox, expireOffers, retryWaiting. Annotations: @Scheduled, @Transactional. Works with: Redis Stream.

### `com.tomato.food_delivery.dispatch.DispatchWorker` (DispatchWorker.java)
consume reads the stream and calls dispatch. Annotations: @Scheduled. Works with: DispatchService.

### `com.tomato.food_delivery.dispatch.DispatchService` (DispatchService.java)
dispatch one order to the nearest eligible rider; rank for batching. Annotations: @Transactional. Works with: Location, repositories.

### `com.tomato.food_delivery.dispatch.RiderOfferService` (RiderOfferService.java)
list and accept. Annotations: @Transactional. Works with: Repositories, events.

## Phase 8: tracking and ETA

### `com.tomato.food_delivery.util.Geo` (Geo.java)
Haversine distance. Annotations: None. Works with: ETA.

### `com.tomato.food_delivery.service.EtaService` (EtaService.java)
travelMinutes and minutes. Annotations: @Service. Works with: Orders, tracking.

### `com.tomato.food_delivery.tracking.TrackingService` (TrackingService.java)
subscribe, onOrderChanged, onLocation, deliver, heartbeat. Annotations: @TransactionalEventListener fires after commit. Works with: Redis pub/sub, SSE.

## Phase 9: AI support

### `com.tomato.food_delivery.support.DelayClassificationService` (DelayClassificationService.java)
classify from timestamps. Annotations: @Service. Works with: Support, admin.

### `com.tomato.food_delivery.support.SupportTools` (SupportTools.java)
CATALOGUE and run for the tools. Annotations: @Component. Works with: Repositories.

### `com.tomato.food_delivery.support.LlmClient` (LlmClient.java)
ask runs the tool-call loop. Annotations: @Component. Works with: AI API, SupportTools.

### `com.tomato.food_delivery.support.SupportService` (SupportService.java)
ask, guard and template fallback. Annotations: @Service. Works with: LlmClient.

### `com.tomato.food_delivery.controller.SupportController` (SupportController.java)
HTTP endpoints for Support; thin, delegates. Annotations: @RestController, @RequestMapping and @Get/@PostMapping map URLs; @Valid validates; @AuthenticationPrincipal gives the user. Works with: Services.

## Phase 10: ops, evaluation, bonus

### `com.tomato.food_delivery.controller.AdminController` (AdminController.java)
HTTP endpoints for Admin; thin, delegates. Annotations: @RestController, @RequestMapping and @Get/@PostMapping map URLs; @Valid validates; @AuthenticationPrincipal gives the user. Works with: Services.

### `com.tomato.food_delivery.controller.EvaluationController` (EvaluationController.java)
HTTP endpoints for Evaluation; thin, delegates. Annotations: @RestController, @RequestMapping and @Get/@PostMapping map URLs; @Valid validates; @AuthenticationPrincipal gives the user. Works with: Services.

### `com.tomato.food_delivery.security.RateLimitFilter` (RateLimitFilter.java)
Redis counter per minute; 429. Annotations: OncePerRequestFilter. Works with: Redis.
