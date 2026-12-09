import { HttpErrorResponse } from '@angular/common/http';
import { Observable, firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';

/** An error with a message that is safe to show to the user. */
export class ApiError extends Error {
  constructor(message: string, public readonly status: number) {
    super(message);
  }
}

export function toApiError(e: unknown): ApiError {
  if (e instanceof ApiError) return e;
  if (e instanceof HttpErrorResponse) {
    if (e.status === 0) {
      return new ApiError(`Cannot reach the server. Is the backend running at ${environment.apiUrl}?`, 0);
    }
    if (e.status === 429) {
      const wait = e.headers.get('Retry-After');
      return new ApiError(`Too many requests. Please try again${wait ? ` in ${wait}s` : ' shortly'}.`, 429);
    }
    const body = e.error;
    const firstFieldError = body?.errors ? (Object.values(body.errors)[0] as string | undefined) : undefined;
    return new ApiError(firstFieldError ?? body?.message ?? `Request failed (${e.status})`, e.status);
  }
  return new ApiError('Something went wrong. Please try again.', -1);
}

/** Runs an HTTP call as a Promise and converts any failure into an {@link ApiError}. */
export async function call<T>(request: Observable<T>): Promise<T> {
  try {
    return await firstValueFrom(request);
  } catch (e) {
    throw toApiError(e);
  }
}
