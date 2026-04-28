package repo

import (
	"context"
	"fmt"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
)

type User struct {
	ID             string
	OrgID          string
	Username       string
	Email          string
	PasswordHash   string
	FullName       string
	IsActive       bool
	FailedAttempts int
	LockedUntil    *time.Time
	CreatedAt      time.Time
}

type Role struct {
	ID   string
	Code string
	Name string
}

type Permission struct {
	Module   string
	Resource string
	Action   string
	Scope    string
}

type UserRepo struct {
	pool *pgxpool.Pool
}

func NewUserRepo(pool *pgxpool.Pool) *UserRepo {
	return &UserRepo{pool: pool}
}

func (r *UserRepo) Create(ctx context.Context, u *User) error {
	_, err := r.pool.Exec(ctx,
		`INSERT INTO auth.users (id, org_id, username, email, password_hash, full_name)
		 VALUES (gen_random_uuid(), $1, $2, $3, $4, $5)`,
		u.OrgID, u.Username, u.Email, u.PasswordHash, u.FullName,
	)
	return err
}

func (r *UserRepo) FindByUsername(ctx context.Context, username string) (*User, error) {
	u := &User{}
	err := r.pool.QueryRow(ctx,
		`SELECT id, org_id, username, email, password_hash, full_name, is_active, failed_attempts, locked_until
		 FROM auth.users WHERE username = $1`, username,
	).Scan(&u.ID, &u.OrgID, &u.Username, &u.Email, &u.PasswordHash,
		&u.FullName, &u.IsActive, &u.FailedAttempts, &u.LockedUntil)
	if err == pgx.ErrNoRows {
		return nil, fmt.Errorf("user not found")
	}
	return u, err
}

func (r *UserRepo) FindByID(ctx context.Context, id string) (*User, error) {
	u := &User{}
	err := r.pool.QueryRow(ctx,
		`SELECT id, org_id, username, email, full_name, is_active
		 FROM auth.users WHERE id = $1`, id,
	).Scan(&u.ID, &u.OrgID, &u.Username, &u.Email, &u.FullName, &u.IsActive)
	if err == pgx.ErrNoRows {
		return nil, fmt.Errorf("user not found")
	}
	return u, err
}

func (r *UserRepo) UpdateLastLogin(ctx context.Context, userID string) error {
	_, err := r.pool.Exec(ctx,
		`UPDATE auth.users SET last_login_at = NOW(), failed_attempts = 0 WHERE id = $1`, userID)
	return err
}

func (r *UserRepo) IncrementFailedAttempts(ctx context.Context, userID string) error {
	_, err := r.pool.Exec(ctx,
		`UPDATE auth.users SET failed_attempts = failed_attempts + 1 WHERE id = $1`, userID)
	return err
}

func (r *UserRepo) LockUser(ctx context.Context, userID string, until time.Time) error {
	_, err := r.pool.Exec(ctx,
		`UPDATE auth.users SET locked_until = $2 WHERE id = $1`, userID, until)
	return err
}

func (r *UserRepo) GetUserRoles(ctx context.Context, userID string) ([]Role, error) {
	rows, err := r.pool.Query(ctx,
		`SELECT r.id, r.code, r.name
		 FROM auth.roles r
		 JOIN auth.user_roles ur ON ur.role_id = r.id
		 WHERE ur.user_id = $1 AND (ur.expires_at IS NULL OR ur.expires_at > NOW())`, userID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var roles []Role
	for rows.Next() {
		var role Role
		if err := rows.Scan(&role.ID, &role.Code, &role.Name); err != nil {
			return nil, err
		}
		roles = append(roles, role)
	}
	return roles, nil
}

func (r *UserRepo) GetUserPermissions(ctx context.Context, userID string) ([]Permission, error) {
	rows, err := r.pool.Query(ctx,
		`SELECT DISTINCT p.module, p.resource, p.action, p.scope
		 FROM auth.permissions p
		 JOIN auth.role_permissions rp ON rp.permission_id = p.id
		 JOIN auth.user_roles ur ON ur.role_id = rp.role_id
		 WHERE ur.user_id = $1 AND (ur.expires_at IS NULL OR ur.expires_at > NOW())`, userID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var perms []Permission
	for rows.Next() {
		var p Permission
		if err := rows.Scan(&p.Module, &p.Resource, &p.Action, &p.Scope); err != nil {
			return nil, err
		}
		perms = append(perms, p)
	}
	return perms, nil
}

func (r *UserRepo) AssignRole(ctx context.Context, userID, roleCode, grantedBy string) error {
	_, err := r.pool.Exec(ctx,
		`INSERT INTO auth.user_roles (user_id, role_id, granted_by)
		 SELECT $1, r.id, $3
		 FROM auth.roles r
		 JOIN auth.users u ON u.org_id = r.org_id
		 WHERE u.id = $1 AND r.code = $2
		 ON CONFLICT (user_id, role_id) DO NOTHING`, userID, roleCode, grantedBy)
	return err
}
