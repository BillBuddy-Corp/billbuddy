variable "aws_region" {
  description = "AWS region to deploy into."
  type        = string
  default     = "eu-west-1"
}

variable "environment" {
  description = "Environment name, used in resource names and tags."
  type        = string
  default     = "prod"
}

variable "instance_type" {
  description = "EC2 instance type for the app host (x86_64)."
  type        = string
  default     = "t3.small"
}

variable "root_volume_gb" {
  description = "Root EBS volume size in GB (holds Docker images, Postgres data and uploads)."
  type        = number
  default     = 20
}

variable "ssh_public_key" {
  description = "Public key installed for the ubuntu user, e.g. the contents of ~/.ssh/id_ed25519.pub."
  type        = string
}

variable "admin_cidr" {
  description = "CIDR allowed to SSH in, e.g. your office IP as x.x.x.x/32. Never 0.0.0.0/0."
  type        = string

  validation {
    condition     = can(cidrhost(var.admin_cidr, 0)) && var.admin_cidr != "0.0.0.0/0"
    error_message = "admin_cidr must be a valid CIDR and must not open SSH to the whole internet."
  }
}

variable "vpc_cidr" {
  description = "CIDR block for the VPC."
  type        = string
  default     = "10.20.0.0/16"
}

variable "public_subnet_cidr" {
  description = "CIDR block for the public subnet."
  type        = string
  default     = "10.20.1.0/24"
}
