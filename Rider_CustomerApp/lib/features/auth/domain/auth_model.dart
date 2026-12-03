import 'package:equatable/equatable.dart';

class AuthUser extends Equatable {
  final String userId;
  final String phone;
  final String? name;
  final String? email;

  const AuthUser({
    required this.userId,
    required this.phone,
    this.name,
    this.email,
  });

  factory AuthUser.fromJson(Map<String, dynamic> json) {
    return AuthUser(
      userId: json['userId'] as String,
      phone: json['phone'] as String,
      name: json['name'] as String?,
      email: json['email'] as String?,
    );
  }

  Map<String, dynamic> toJson() {
    return {
      'userId': userId,
      'phone': phone,
      'name': name,
      'email': email,
    };
  }

  @override
  List<Object?> get props => [userId, phone, name, email];
}

class AuthState {
  final bool isAuthenticated;
  final AuthUser? user;
  final bool isLoading;
  final String? maskedEmail;
  final String? error;

  const AuthState({
    required this.isAuthenticated,
    required this.user,
    required this.isLoading,
    this.maskedEmail,
    required this.error,
  });

  const AuthState.initial()
      : isAuthenticated = false,
        user = null,
        isLoading = false,
        maskedEmail = null,
        error = null;

  AuthState copyWith({
    bool? isAuthenticated,
    AuthUser? user,
    bool? isLoading,
    String? maskedEmail,
    String? error,
    bool clearUser = false,
    bool clearError = false,
  }) {
    return AuthState(
      isAuthenticated: isAuthenticated ?? this.isAuthenticated,
      user: clearUser ? null : (user ?? this.user),
      isLoading: isLoading ?? this.isLoading,
      maskedEmail: maskedEmail ?? this.maskedEmail,
      error: clearError ? null : (error ?? this.error),
    );
  }
}
