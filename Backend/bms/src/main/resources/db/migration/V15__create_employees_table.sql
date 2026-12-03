CREATE TABLE employees (
                           id UUID PRIMARY KEY,
                           user_id UUID NOT NULL UNIQUE REFERENCES users(id),
                           employee_number VARCHAR(50) NOT NULL UNIQUE,
                           status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
                           created_at TIMESTAMP WITH TIME ZONE NOT NULL,
                           updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);