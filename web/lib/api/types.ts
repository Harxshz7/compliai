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

export type Business = {
  id: string;
  name: string;
  legalType: string | null;
  sector: string | null;
  employeeCount: number | null;
  state: string | null;
  district: string | null;
  createdAt: string;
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
