import { afterEach } from "vitest";
import { cleanup } from "@testing-library/react";
afterEach(cleanup);

window.PointerEvent = MouseEvent;

globalThis.ResizeObserver = class { observe() {} unobserve() {} disconnect() {} };
