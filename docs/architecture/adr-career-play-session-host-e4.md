# ADR：E4 Career in-memory play session host

## Status

`ADOPTED` for the E4.2 application-host slice.

## Context

Career root creation and formal trading query/command facades exist, but no non-UI application object owns their lifecycle as one playable in-memory session. Career persistence remains `UNSUPPORTED`; the application must not construct or expose a route that implies durable save/load is available.

## Decision

- Add `CareerPlaySession` as an application-lifecycle owner. It creates only through `GameSessionRuntime.createCareer(seed, clock)`, exposes the current generation plus detached `FormalTradingQueryFacade` and `FormalTradingCommandGateway`, and closes the owned root on shutdown.
- The application object does not expose `StockMarketModel`, repository, codec, or raw runtime references. The existing root scheduler remains the only tick owner.
- Its formal command gateway is explicitly in-memory Career mode. Save/load return a fixed unsupported result before persistence access; the host has no repository and cannot enable Career persistence.
- No UI, News/event, restore/publish, or additional game rules are added.

## Alternatives and Trade-offs

- Exposing the model/runtime directly would bypass detached projections and make future UI integration depend on internal lifecycle ownership; rejected.
- Injecting the V1 file repository would create a misleading save path and risk filesystem I/O; rejected. This host intentionally loses the session when closed.

## Compatibility and Rollback

Existing runtime and Legacy/Sandbox gateways remain unchanged. Rollback removes the host factory and in-memory gateway constructor; it does not alter Career state semantics or storage capability.

## Reopen Trigger

Reopen before adding durable save/load, restart recovery, Career News/event startup, or a second scheduler owner.
