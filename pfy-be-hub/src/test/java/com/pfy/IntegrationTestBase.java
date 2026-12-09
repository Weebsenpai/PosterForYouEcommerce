package com.pfy;

/**
 * Base class for tests that start the whole application.
 * A developer's local ./.env can activate the "prod" profile and point at the real Supabase database, so tests must
 * never read it: this points the .env location at a file that does not exist before any Spring context is built.
 */
abstract class IntegrationTestBase {

    static {
        System.setProperty("PFY_ENV_FILE", "./no-local-env-in-tests");
    }
}
