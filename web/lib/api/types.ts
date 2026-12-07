export type User = {
  id: string;
  tenantId: string;
  email: string;
  fullName: string;
  roles: string[];
};

export type TokenResponse = {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  user: User;
};

export type LoginInput = {
  email: string;
  password: string;
};

export type RegisterInput = {
  tenantName: string;
  fullName: string;
  email: string;
  password: string;
};
