package middleware

import (
	"context"
	"net/http"
	"strings"

	"erp/services/api-gateway/internal/grpcclient"
)

type contextKey string

const (
	UserIDKey contextKey = "user_id"
	OrgIDKey  contextKey = "org_id"
	RolesKey  contextKey = "roles"
)

// Auth middleware validates JWT via auth-service gRPC call.
func Auth(authClient *grpcclient.AuthClient) func(http.Handler) http.Handler {
	return func(next http.Handler) http.Handler {
		return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			header := r.Header.Get("Authorization")
			if header == "" {
				http.Error(w, `{"error":"missing authorization header"}`, http.StatusUnauthorized)
				return
			}

			token := strings.TrimPrefix(header, "Bearer ")
			if token == header {
				http.Error(w, `{"error":"invalid authorization format"}`, http.StatusUnauthorized)
				return
			}

			result, err := authClient.ValidateToken(r.Context(), token)
			if err != nil || !result.Valid {
				http.Error(w, `{"error":"invalid or expired token"}`, http.StatusUnauthorized)
				return
			}

			// Inject user info into context
			ctx := context.WithValue(r.Context(), UserIDKey, result.UserID)
			ctx = context.WithValue(ctx, OrgIDKey, result.OrgID)
			ctx = context.WithValue(ctx, RolesKey, result.Roles)
			next.ServeHTTP(w, r.WithContext(ctx))
		})
	}
}
