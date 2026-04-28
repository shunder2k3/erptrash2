package service

import (
	"context"
	"fmt"
	"time"

	"erp/services/auth-service/internal/cache"
	"erp/services/auth-service/internal/repo"

	"github.com/golang-jwt/jwt/v5"
	"golang.org/x/crypto/bcrypt"
)

const (
	accessTokenTTL  = 2 * time.Hour
	refreshTokenTTL = 7 * 24 * time.Hour
	sessionTTL      = 30 * time.Minute
	maxFailedLogin  = 5
	lockDuration    = 30 * time.Minute
)

type AuthService struct {
	repo      *repo.UserRepo
	cache     *cache.RedisCache
	jwtSecret []byte
}

func NewAuthService(repo *repo.UserRepo, cache *cache.RedisCache, jwtSecret string) *AuthService {
	return &AuthService{
		repo:      repo,
		cache:     cache,
		jwtSecret: []byte(jwtSecret),
	}
}

// --- Register ---

type RegisterInput struct {
	OrgID    string
	Username string
	Email    string
	Password string
	FullName string
}

type UserOutput struct {
	ID       string
	OrgID    string
	Username string
	Email    string
	FullName string
	IsActive bool
}

func (s *AuthService) Register(ctx context.Context, in RegisterInput) (*UserOutput, error) {
	hash, err := bcrypt.GenerateFromPassword([]byte(in.Password), bcrypt.DefaultCost)
	if err != nil {
		return nil, fmt.Errorf("hash password: %w", err)
	}

	user := &repo.User{
		OrgID:        in.OrgID,
		Username:     in.Username,
		Email:        in.Email,
		PasswordHash: string(hash),
		FullName:     in.FullName,
	}
	if err := s.repo.Create(ctx, user); err != nil {
		return nil, fmt.Errorf("create user: %w", err)
	}

	// Fetch created user to get ID
	created, err := s.repo.FindByUsername(ctx, in.Username)
	if err != nil {
		return nil, err
	}

	return &UserOutput{
		ID:       created.ID,
		OrgID:    created.OrgID,
		Username: created.Username,
		Email:    created.Email,
		FullName: created.FullName,
		IsActive: created.IsActive,
	}, nil
}

// --- Login ---

type LoginOutput struct {
	AccessToken  string
	RefreshToken string
	ExpiresAt    int64
	User         UserOutput
}

func (s *AuthService) Login(ctx context.Context, username, password string) (*LoginOutput, error) {
	user, err := s.repo.FindByUsername(ctx, username)
	if err != nil {
		return nil, fmt.Errorf("invalid credentials")
	}

	// Check lock
	if s.cache.IsUserLocked(ctx, user.ID) {
		return nil, fmt.Errorf("account locked, try again later")
	}
	if user.LockedUntil != nil && user.LockedUntil.After(time.Now()) {
		return nil, fmt.Errorf("account locked until %v", user.LockedUntil)
	}

	if !user.IsActive {
		return nil, fmt.Errorf("account deactivated")
	}

	// Verify password
	if err := bcrypt.CompareHashAndPassword([]byte(user.PasswordHash), []byte(password)); err != nil {
		s.repo.IncrementFailedAttempts(ctx, user.ID)
		count, _ := s.cache.IncrFailedLogin(ctx, user.ID)
		if count >= maxFailedLogin {
			lockUntil := time.Now().Add(lockDuration)
			s.repo.LockUser(ctx, user.ID, lockUntil)
			s.cache.LockUser(ctx, user.ID, lockDuration)
		}
		return nil, fmt.Errorf("invalid credentials")
	}

	// Success - reset failed attempts
	s.repo.UpdateLastLogin(ctx, user.ID)
	s.cache.ResetFailedLogin(ctx, user.ID)

	// Get roles
	roles, _ := s.repo.GetUserRoles(ctx, user.ID)
	roleCodes := make([]string, len(roles))
	for i, r := range roles {
		roleCodes[i] = r.Code
	}

	// Generate tokens
	expiresAt := time.Now().Add(accessTokenTTL)
	accessToken, err := s.generateToken(user.ID, user.OrgID, roleCodes, expiresAt)
	if err != nil {
		return nil, fmt.Errorf("generate token: %w", err)
	}

	refreshToken, err := s.generateToken(user.ID, user.OrgID, roleCodes, time.Now().Add(refreshTokenTTL))
	if err != nil {
		return nil, fmt.Errorf("generate refresh token: %w", err)
	}

	// Store session in Redis
	s.cache.SetSession(ctx, accessToken[:16], user.ID, user.OrgID, roleCodes, sessionTTL)

	return &LoginOutput{
		AccessToken:  accessToken,
		RefreshToken: refreshToken,
		ExpiresAt:    expiresAt.Unix(),
		User: UserOutput{
			ID:       user.ID,
			OrgID:    user.OrgID,
			Username: user.Username,
			Email:    user.Email,
			FullName: user.FullName,
			IsActive: user.IsActive,
		},
	}, nil
}

// --- Validate Token ---

type TokenClaims struct {
	UserID string
	OrgID  string
	Roles  []string
}

func (s *AuthService) ValidateToken(ctx context.Context, tokenStr string) (*TokenClaims, error) {
	token, err := jwt.Parse(tokenStr, func(t *jwt.Token) (interface{}, error) {
		if _, ok := t.Method.(*jwt.SigningMethodHMAC); !ok {
			return nil, fmt.Errorf("unexpected signing method")
		}
		return s.jwtSecret, nil
	})
	if err != nil || !token.Valid {
		return nil, fmt.Errorf("invalid token")
	}

	claims, ok := token.Claims.(jwt.MapClaims)
	if !ok {
		return nil, fmt.Errorf("invalid claims")
	}

	userID, _ := claims["sub"].(string)
	orgID, _ := claims["org"].(string)
	rolesRaw, _ := claims["roles"].([]interface{})

	roles := make([]string, len(rolesRaw))
	for i, r := range rolesRaw {
		roles[i], _ = r.(string)
	}

	return &TokenClaims{
		UserID: userID,
		OrgID:  orgID,
		Roles:  roles,
	}, nil
}

// --- Refresh Token ---

func (s *AuthService) RefreshToken(ctx context.Context, refreshTokenStr string) (*LoginOutput, error) {
	claims, err := s.ValidateToken(ctx, refreshTokenStr)
	if err != nil {
		return nil, fmt.Errorf("invalid refresh token")
	}

	user, err := s.repo.FindByID(ctx, claims.UserID)
	if err != nil || !user.IsActive {
		return nil, fmt.Errorf("user not found or inactive")
	}

	roles, _ := s.repo.GetUserRoles(ctx, claims.UserID)
	roleCodes := make([]string, len(roles))
	for i, r := range roles {
		roleCodes[i] = r.Code
	}

	expiresAt := time.Now().Add(accessTokenTTL)
	accessToken, err := s.generateToken(user.ID, user.OrgID, roleCodes, expiresAt)
	if err != nil {
		return nil, err
	}
	newRefresh, err := s.generateToken(user.ID, user.OrgID, roleCodes, time.Now().Add(refreshTokenTTL))
	if err != nil {
		return nil, err
	}

	return &LoginOutput{
		AccessToken:  accessToken,
		RefreshToken: newRefresh,
		ExpiresAt:    expiresAt.Unix(),
		User: UserOutput{
			ID:       user.ID,
			OrgID:    user.OrgID,
			Username: user.Username,
			Email:    user.Email,
			FullName: user.FullName,
			IsActive: user.IsActive,
		},
	}, nil
}

// --- Logout ---

func (s *AuthService) Logout(ctx context.Context, tokenStr string) error {
	claims, err := s.ValidateToken(ctx, tokenStr)
	if err != nil {
		return nil
	}
	s.cache.DeleteSession(ctx, tokenStr[:16], claims.UserID)
	return nil
}

// --- Get Permissions ---

func (s *AuthService) GetPermissions(ctx context.Context, userID string) ([]cache.PermEntry, error) {
	// Try cache first
	cached, err := s.cache.GetPermissions(ctx, userID)
	if err == nil && len(cached) > 0 {
		return cached, nil
	}

	// Load from DB
	perms, err := s.repo.GetUserPermissions(ctx, userID)
	if err != nil {
		return nil, err
	}

	entries := make([]cache.PermEntry, len(perms))
	for i, p := range perms {
		entries[i] = cache.PermEntry{
			Module:   p.Module,
			Resource: p.Resource,
			Action:   p.Action,
			Scope:    p.Scope,
		}
	}

	// Cache for 5 min
	s.cache.SetPermissions(ctx, userID, entries)
	return entries, nil
}

// --- Assign Role ---

func (s *AuthService) AssignRole(ctx context.Context, userID, roleCode, grantedBy string) error {
	return s.repo.AssignRole(ctx, userID, roleCode, grantedBy)
}

// --- Internal ---

func (s *AuthService) generateToken(userID, orgID string, roles []string, exp time.Time) (string, error) {
	claims := jwt.MapClaims{
		"sub":   userID,
		"org":   orgID,
		"roles": roles,
		"exp":   exp.Unix(),
		"iat":   time.Now().Unix(),
	}
	token := jwt.NewWithClaims(jwt.SigningMethodHS256, claims)
	return token.SignedString(s.jwtSecret)
}
