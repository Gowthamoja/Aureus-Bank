import { configureStore } from "@reduxjs/toolkit";

// A valid placeholder reducer until we add the banking feature slices.
const rootReducer = (state = {}) => state;

export const store = configureStore({
  reducer: rootReducer,
});

export type RootState = ReturnType<typeof store.getState>;
export type AppDispatch = typeof store.dispatch;
